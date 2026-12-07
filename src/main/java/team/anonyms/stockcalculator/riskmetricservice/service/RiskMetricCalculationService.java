package team.anonyms.stockcalculator.riskmetricservice.service;

import io.quarkus.narayana.jta.QuarkusTransaction;
import io.quarkus.scheduler.Scheduled;
import io.smallrye.mutiny.infrastructure.Infrastructure;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.persistence.EntityNotFoundException;
import lombok.extern.slf4j.Slf4j;
import org.eclipse.microprofile.config.inject.ConfigProperty;
import team.anonyms.stockcalculator.riskmetricservice.dto.service.kafka.ParsingRequest;
import team.anonyms.stockcalculator.riskmetricservice.dto.service.kafka.ParsingResult;
import team.anonyms.stockcalculator.riskmetricservice.entity.HypotheticalTrade;
import team.anonyms.stockcalculator.riskmetricservice.entity.Scenario;
import team.anonyms.stockcalculator.riskmetricservice.repository.HypotheticalTradeRepository;
import team.anonyms.stockcalculator.riskmetricservice.repository.RiskMetricRepository;
import team.anonyms.stockcalculator.riskmetricservice.repository.ScenarioRepository;
import team.anonyms.stockcalculator.riskmetricservice.service.cache.InstrumentSnapshotCache;
import team.anonyms.stockcalculator.riskmetricservice.service.kafka.KafkaProducerService;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/**
 * Calculates risk metrics of hypothetical trades and keeps calculation statuses of trades and scenarios:
 * <ol>
 *     <li>a trade whose instrument has a snapshot of the current day window in Redis is calculated at once;</li>
 *     <li>otherwise the snapshot is requested from the parsing service, and the trade and its scenario are PARSING;</li>
 *     <li>when the parsing service answers, the trade is CALCULATED or FAILED. The scenario is CALCULATED when none of
 *     its trades is PARSING or CREATED.</li>
 * </ol>
 * Statuses of trades of a scenario are changed only under the lock of the scenario, see
 * {@link ScenarioService#lockScenario(UUID)}. Requests to Redis and Kafka are made outside transactions.
 */
@Slf4j
@ApplicationScoped
public class RiskMetricCalculationService {
    private final ScenarioService scenarioService;
    private final CalculatorService calculatorService;
    private final InstrumentSnapshotCache instrumentSnapshotCache;
    private final KafkaProducerService kafkaProducerService;
    private final ScenarioRepository scenarioRepository;
    private final HypotheticalTradeRepository hypotheticalTradeRepository;
    private final RiskMetricRepository riskMetricRepository;
    private final Duration parsingTimeout;

    public RiskMetricCalculationService(
            ScenarioService scenarioService,
            CalculatorService calculatorService,
            InstrumentSnapshotCache instrumentSnapshotCache,
            KafkaProducerService kafkaProducerService,
            ScenarioRepository scenarioRepository,
            HypotheticalTradeRepository hypotheticalTradeRepository,
            RiskMetricRepository riskMetricRepository,
            @ConfigProperty(name = "risk.parsing-timeout", defaultValue = "PT10M") Duration parsingTimeout
    ) {
        this.scenarioService = scenarioService;
        this.calculatorService = calculatorService;
        this.instrumentSnapshotCache = instrumentSnapshotCache;
        this.kafkaProducerService = kafkaProducerService;
        this.scenarioRepository = scenarioRepository;
        this.hypotheticalTradeRepository = hypotheticalTradeRepository;
        this.riskMetricRepository = riskMetricRepository;
        this.parsingTimeout = parsingTimeout;
    }

    public void calculateScenario(UUID userId, UUID scenarioId) {
        List<String> isins = QuarkusTransaction.requiringNew().call(
                () -> hypotheticalTradeRepository.findAllHypotheticalTradesByScenario(
                                scenarioService.validateUserOnIdorAndReturnScenario(userId, scenarioId)
                        )
                        .stream()
                        .map(HypotheticalTrade::getIsin)
                        .toList()
        );

        Map<String, ParsingResult.InstrumentSnapshot> cachedSnapshots = instrumentSnapshotCache.findAll(isins);

        List<ParsingRequest> parsingRequests = QuarkusTransaction.requiringNew().call(() -> {
            Scenario scenario = scenarioService.lockScenario(scenarioId);

            List<ParsingRequest> requests = new ArrayList<>();
            hypotheticalTradeRepository.findAllHypotheticalTradesByScenario(scenario).forEach(
                    hypotheticalTrade -> startCalculation(hypotheticalTrade, cachedSnapshots).ifPresent(requests::add)
            );

            scenarioService.refreshStatus(scenario);
            return requests;
        });

        // Sent after the commit, so a fast answer finds its trade PARSING
        parsingRequests.forEach(this::sendParsingRequest);
    }

    public void calculateHypotheticalTrade(UUID userId, UUID hypotheticalTradeId) {
        HypotheticalTrade requested = QuarkusTransaction.requiringNew().call(() -> {
            HypotheticalTrade hypotheticalTrade = findHypotheticalTrade(hypotheticalTradeId);
            scenarioService.validateUserOnIdor(userId, hypotheticalTrade.getScenario());
            return hypotheticalTrade;
        });

        Map<String, ParsingResult.InstrumentSnapshot> cachedSnapshots = instrumentSnapshotCache.findAll(
                List.of(requested.getIsin())
        );

        Optional<ParsingRequest> parsingRequest = QuarkusTransaction.requiringNew().call(() -> {
            Scenario scenario = scenarioService.lockScenario(requested.getScenario().getId());
            Optional<ParsingRequest> request = startCalculation(
                    findHypotheticalTrade(hypotheticalTradeId),
                    cachedSnapshots
            );

            scenarioService.refreshStatus(scenario);
            return request;
        });

        parsingRequest.ifPresent(this::sendParsingRequest);
    }

    /**
     * Calculates risk metrics of the hypothetical trade the snapshot is requested for, or marks it FAILED
     */
    public void handleParsingResult(ParsingResult parsingResult) {
        boolean parsed = parsingResult.status() == ParsingResult.Status.SUCCESS
                && parsingResult.instrumentSnapshot() != null;

        if (parsed && parsingResult.isin() != null) {
            instrumentSnapshotCache.put(parsingResult.isin(), parsingResult.instrumentSnapshot());
        }

        Optional<UUID> hypotheticalTradeId = QuarkusTransaction.requiringNew().call(
                () -> findHypotheticalTradeId(parsingResult)
        );
        if (hypotheticalTradeId.isEmpty()) {
            log.atWarn()
                    .setMessage("Hypothetical trade of the parsing result is not found, it may have been deleted")
                    .addKeyValue("scenarioId", parsingResult.scenarioId())
                    .addKeyValue("isin", parsingResult.isin())
                    .log();
            return;
        }

        try {
            QuarkusTransaction.requiringNew().run(
                    () -> applyParsingResult(hypotheticalTradeId.get(), parsingResult, parsed)
            );
        } catch (RuntimeException e) {
            log.atError()
                    .setMessage("Parsing result cannot be applied")
                    .addKeyValue("hypotheticalTradeId", hypotheticalTradeId.get())
                    .addKeyValue("isin", parsingResult.isin())
                    .setCause(e)
                    .log();

            failIfWaitingForParsing(
                    hypotheticalTradeId.get(),
                    null,
                    "Risk metrics cannot be calculated: " + messageOf(e)
            );
        }
    }

    /**
     * Marks trades waiting for the parsing service too long as FAILED, so their scenarios do not stay PARSING if
     * a request or an answer is lost. A late answer is still used.
     */
    @Scheduled(every = "1m", concurrentExecution = Scheduled.ConcurrentExecution.SKIP)
    void failTimedOutParsing() {
        Instant requestedBefore = Instant.now().minus(parsingTimeout);

        QuarkusTransaction.requiringNew()
                .call(() -> hypotheticalTradeRepository.findIdsWaitingForParsingSince(requestedBefore))
                .forEach(hypotheticalTradeId -> failIfWaitingForParsing(
                        hypotheticalTradeId,
                        requestedBefore,
                        "Parsing service has not sent a snapshot of the instrument in " + describe(parsingTimeout)
                                + "; please, calculate again later"
                ));
    }

    /**
     * @return e.g. "10 minutes" or "45 seconds"
     */
    static String describe(Duration duration) {
        long minutes = duration.toMinutes();
        if (minutes > 0 && duration.toSecondsPart() == 0) {
            return minutes + (minutes == 1 ? " minute" : " minutes");
        }

        long seconds = duration.toSeconds();
        return seconds + (seconds == 1 ? " second" : " seconds");
    }

    /**
     * @return request of a snapshot if there is no fresh one in Redis
     */
    private Optional<ParsingRequest> startCalculation(
            HypotheticalTrade hypotheticalTrade,
            Map<String, ParsingResult.InstrumentSnapshot> cachedSnapshots
    ) {
        if (riskMetricRepository.findAllRiskMetricsByHypotheticalTrade(hypotheticalTrade).isEmpty()) {
            // No risk metrics are requested, so there is nothing to calculate
            hypotheticalTrade.markCalculated();
            return Optional.empty();
        }

        ParsingResult.InstrumentSnapshot cachedSnapshot = cachedSnapshots.get(
                InstrumentSnapshotCache.normalize(hypotheticalTrade.getIsin())
        );

        if (cachedSnapshot != null) {
            log.atInfo()
                    .setMessage("Snapshot from Redis is used")
                    .addKeyValue("hypotheticalTradeId", hypotheticalTrade.getId())
                    .addKeyValue("isin", hypotheticalTrade.getIsin())
                    .addKeyValue("instrumentSnapshotId", cachedSnapshot.id())
                    .addKeyValue("fetchedAt", cachedSnapshot.fetchedAt())
                    .log();

            calculate(hypotheticalTrade, cachedSnapshot);
            return Optional.empty();
        }

        hypotheticalTrade.markParsingRequested(Instant.now());

        return Optional.of(new ParsingRequest(
                hypotheticalTrade.getScenario().getId(),
                hypotheticalTrade.getId(),
                hypotheticalTrade.getIsin()
        ));
    }

    private void applyParsingResult(UUID hypotheticalTradeId, ParsingResult parsingResult, boolean parsed) {
        Optional<UUID> scenarioId = hypotheticalTradeRepository.findScenarioId(hypotheticalTradeId);
        if (scenarioId.isEmpty()) {
            log.atWarn()
                    .setMessage("Hypothetical trade has been deleted, the parsing result is skipped")
                    .addKeyValue("hypotheticalTradeId", hypotheticalTradeId)
                    .log();
            return;
        }

        Scenario scenario = scenarioService.lockScenario(scenarioId.get());
        // Read after the lock, so its status is the latest
        HypotheticalTrade hypotheticalTrade = hypotheticalTradeRepository.findById(hypotheticalTradeId);
        if (hypotheticalTrade == null) {
            return;
        }

        if (!InstrumentSnapshotCache.normalize(hypotheticalTrade.getIsin())
                .equals(InstrumentSnapshotCache.normalize(parsingResult.isin()))) {
            log.atInfo()
                    .setMessage("Instrument of the hypothetical trade has been changed, the parsing result is skipped")
                    .addKeyValue("hypotheticalTradeId", hypotheticalTradeId)
                    .addKeyValue("requestedIsin", parsingResult.isin())
                    .addKeyValue("isin", hypotheticalTrade.getIsin())
                    .log();
            return;
        }

        if (parsed) {
            calculate(hypotheticalTrade, parsingResult.instrumentSnapshot());
        } else if (hypotheticalTrade.getCalculationStatus() == HypotheticalTrade.CalculationStatus.PARSING
                || hypotheticalTrade.getCalculationStatus() == HypotheticalTrade.CalculationStatus.FAILED) {
            // A failure of a repeated request does not override a successful calculation
            hypotheticalTrade.markFailed(
                    parsingResult.errorMessage() != null ? parsingResult.errorMessage() : "Instrument cannot be parsed"
            );

            log.atWarn()
                    .setMessage("Instrument is not parsed, risk metrics are not calculated")
                    .addKeyValue("hypotheticalTradeId", hypotheticalTradeId)
                    .addKeyValue("isin", parsingResult.isin())
                    .addKeyValue("error", parsingResult.errorMessage())
                    .log();
        }

        scenarioService.refreshStatus(scenario);
    }

    private void calculate(HypotheticalTrade hypotheticalTrade, ParsingResult.InstrumentSnapshot instrumentSnapshot) {
        try {
            calculatorService.calculateRiskMetrics(hypotheticalTrade, instrumentSnapshot);
            hypotheticalTrade.markCalculated();
        } catch (RuntimeException e) {
            log.atWarn()
                    .setMessage("Risk metrics cannot be calculated")
                    .addKeyValue("hypotheticalTradeId", hypotheticalTrade.getId())
                    .addKeyValue("isin", hypotheticalTrade.getIsin())
                    .addKeyValue("instrumentSnapshotId", instrumentSnapshot.id())
                    .addKeyValue("error", e.toString())
                    .log();

            hypotheticalTrade.markFailed("Risk metrics cannot be calculated: " + messageOf(e));
        }
    }

    private void sendParsingRequest(ParsingRequest parsingRequest) {
        try {
            kafkaProducerService.sendParsingRequest(parsingRequest).whenComplete((ignored, failure) -> {
                if (failure != null) {
                    // Callbacks of Kafka must not block, so the trade is updated on a worker thread
                    Infrastructure.getDefaultWorkerPool().execute(() -> failParsingRequest(parsingRequest, failure));
                }
            });
        } catch (RuntimeException e) {
            failParsingRequest(parsingRequest, e);
        }
    }

    private void failParsingRequest(ParsingRequest parsingRequest, Throwable failure) {
        log.atError()
                .setMessage("Parsing request cannot be sent")
                .addKeyValue("hypotheticalTradeId", parsingRequest.hypotheticalTradeId())
                .addKeyValue("isin", parsingRequest.isin())
                .setCause(failure)
                .log();

        failIfWaitingForParsing(
                parsingRequest.hypotheticalTradeId(),
                null,
                "Parsing request cannot be sent: " + messageOf(failure)
        );
    }

    /**
     * Marks the hypothetical trade FAILED if it is still waiting for a snapshot
     *
     * @param requestedBefore if not {@code null}, only a trade waiting since an earlier time is marked
     */
    private void failIfWaitingForParsing(UUID hypotheticalTradeId, Instant requestedBefore, String error) {
        try {
            QuarkusTransaction.requiringNew().run(() -> {
                Optional<UUID> scenarioId = hypotheticalTradeRepository.findScenarioId(hypotheticalTradeId);
                if (scenarioId.isEmpty()) {
                    return;
                }

                Scenario scenario = scenarioService.lockScenario(scenarioId.get());
                HypotheticalTrade hypotheticalTrade = hypotheticalTradeRepository.findById(hypotheticalTradeId);

                boolean waiting = hypotheticalTrade != null
                        && hypotheticalTrade.getCalculationStatus() == HypotheticalTrade.CalculationStatus.PARSING
                        && (requestedBefore == null
                        || (hypotheticalTrade.getParsingRequestedAt() != null
                        && hypotheticalTrade.getParsingRequestedAt().isBefore(requestedBefore)));

                if (waiting) {
                    hypotheticalTrade.markFailed(error);
                    scenarioService.refreshStatus(scenario);

                    log.atWarn()
                            .setMessage("Hypothetical trade is failed")
                            .addKeyValue("hypotheticalTradeId", hypotheticalTradeId)
                            .addKeyValue("isin", hypotheticalTrade.getIsin())
                            .addKeyValue("error", error)
                            .log();
                }
            });
        } catch (RuntimeException e) {
            log.atError()
                    .setMessage("Hypothetical trade cannot be marked as failed")
                    .addKeyValue("hypotheticalTradeId", hypotheticalTradeId)
                    .setCause(e)
                    .log();
        }
    }

    private Optional<UUID> findHypotheticalTradeId(ParsingResult parsingResult) {
        if (parsingResult.hypotheticalTradeId() != null) {
            return Optional.of(parsingResult.hypotheticalTradeId());
        }

        // Results of requests sent before hypotheticalTradeId was added to the contract have only ISIN and scenario
        if (parsingResult.scenarioId() == null) {
            return Optional.empty();
        }

        Scenario scenario = scenarioRepository.findById(parsingResult.scenarioId());

        return scenario == null
                ? Optional.empty()
                : Optional.ofNullable(hypotheticalTradeRepository.findByIsinAndScenario(parsingResult.isin(), scenario))
                .map(HypotheticalTrade::getId);
    }

    private HypotheticalTrade findHypotheticalTrade(UUID hypotheticalTradeId) {
        HypotheticalTrade hypotheticalTrade = hypotheticalTradeRepository.findById(hypotheticalTradeId);

        if (hypotheticalTrade == null) {
            throw new EntityNotFoundException("HypotheticalTrade is not found; id=" + hypotheticalTradeId);
        }

        return hypotheticalTrade;
    }

    private static String messageOf(Throwable throwable) {
        return throwable.getMessage() != null ? throwable.getMessage() : throwable.getClass().getSimpleName();
    }
}
