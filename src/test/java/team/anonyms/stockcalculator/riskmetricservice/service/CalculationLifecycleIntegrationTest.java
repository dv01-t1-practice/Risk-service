package team.anonyms.stockcalculator.riskmetricservice.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import io.quarkus.narayana.jta.QuarkusTransaction;
import io.quarkus.redis.datasource.RedisDataSource;
import io.quarkus.test.InjectMock;
import io.quarkus.test.junit.QuarkusTest;
import io.quarkus.test.junit.TestProfile;
import jakarta.inject.Inject;
import jakarta.persistence.EntityNotFoundException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import team.anonyms.stockcalculator.riskmetricservice.dto.service.kafka.ParsingRequest;
import team.anonyms.stockcalculator.riskmetricservice.dto.service.kafka.ParsingResult;
import team.anonyms.stockcalculator.riskmetricservice.entity.HypotheticalTrade;
import team.anonyms.stockcalculator.riskmetricservice.entity.RiskMetric;
import team.anonyms.stockcalculator.riskmetricservice.entity.Scenario;
import team.anonyms.stockcalculator.riskmetricservice.repository.HypotheticalTradeRepository;
import team.anonyms.stockcalculator.riskmetricservice.repository.RiskMetricCalculationResultRepository;
import team.anonyms.stockcalculator.riskmetricservice.repository.RiskMetricRepository;
import team.anonyms.stockcalculator.riskmetricservice.repository.ScenarioRepository;
import team.anonyms.stockcalculator.riskmetricservice.service.cache.InstrumentSnapshotCache;
import team.anonyms.stockcalculator.riskmetricservice.service.kafka.KafkaProducerService;
import team.anonyms.stockcalculator.riskmetricservice.support.CalculationTestProfile;

import java.io.IOException;
import java.time.Duration;
import java.time.Instant;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;
import static team.anonyms.stockcalculator.riskmetricservice.entity.HypotheticalTrade.CalculationStatus.*;

@QuarkusTest
@TestProfile(CalculationTestProfile.class)
class CalculationLifecycleIntegrationTest {
    private static final String CODE = "SU26238RMFS4";

    @Inject RedisDataSource redis;
    @Inject RiskMetricCalculationService calculations;
    @Inject ScenarioRepository scenarios;
    @Inject HypotheticalTradeRepository trades;
    @Inject RiskMetricRepository metrics;
    @Inject RiskMetricCalculationResultRepository results;
    @Inject InstrumentSnapshotCache cache;
    @Inject ObjectMapper mapper;
    @InjectMock KafkaProducerService producer;

    private final UUID owner = UUID.randomUUID();

    @BeforeEach
    void clearSnapshot() {
        redis.key().del("instrument-snapshot:" + CODE);
    }

    @Test
    void timesOutOnlyOverdueTradesAndAcceptsLateSuccess() throws IOException {
        Position overdue = position(true);
        Position recent = position(true);
        markWaiting(overdue, Duration.ofMinutes(11));
        markWaiting(recent, Duration.ofMinutes(1));

        calculations.failTimedOutParsing();

        assertState(overdue, FAILED, Scenario.ScenarioStatus.CALCULATED);
        assertTrue(trade(overdue).getCalculationError().contains("10 minutes"));
        assertState(recent, PARSING, Scenario.ScenarioStatus.PARSING);

        var snapshot = snapshot(overdue);
        calculations.handleParsingResult(success(overdue, snapshot));

        assertCalculated(overdue, snapshot);
        assertNull(trade(overdue).getCalculationError());
    }

    @Test
    void duplicateSuccessAndLateFailureCannotDuplicateOrEraseTheCalculation() throws IOException {
        Position position = position(true);
        markWaiting(position, Duration.ZERO);
        var snapshot = snapshot(position);
        ParsingResult event = success(position, snapshot);

        calculations.handleParsingResult(event);
        calculations.handleParsingResult(event);
        calculations.handleParsingResult(failure(position, "late error"));

        assertCalculated(position, snapshot);
        assertEquals(1, results.count("riskMetricId", position.metricId()));
        assertNull(trade(position).getCalculationError());
    }

    @Test
    void scenarioRequestsSnapshotAndPersistsSuccessfulReply() throws IOException {
        Position position = position(true);
        var delivery = new CompletableFuture<Void>();
        when(producer.sendParsingRequest(any())).thenReturn(delivery);
        calculations.calculateScenario(owner, position.scenarioId());
        verify(producer).sendParsingRequest(new ParsingRequest(position.scenarioId(), position.tradeId(), position.code()));
        assertState(position, PARSING, Scenario.ScenarioStatus.PARSING);
        var snapshot = snapshot(position);
        calculations.handleParsingResult(success(position, snapshot));
        delivery.complete(null);

        assertCalculated(position, snapshot);
    }

    @Test
    void changedInstrumentIgnoresSuccessAndFailureForOldIsin() throws IOException {
        Position position = position(true);
        markWaiting(position, Duration.ZERO);
        QuarkusTransaction.requiringNew().run(() -> trades.findById(position.tradeId()).setIsin("RU000A10DQA8"));

        calculations.handleParsingResult(success(position, snapshot(position)));
        calculations.handleParsingResult(failure(position, "obsolete"));

        assertState(position, PARSING, Scenario.ScenarioStatus.PARSING);
        assertNull(trade(position).getCalculationError());
        assertNull(results.findById(position.metricId()));
    }

    @Test
    void replyForDeletedTradeDoesNotResurrectIt() {
        Position position = position(false);
        QuarkusTransaction.requiringNew().run(() -> trades.deleteById(position.tradeId()));

        calculations.handleParsingResult(failure(position, "removed"));

        assertNull(trade(position));
        assertEquals(Scenario.ScenarioStatus.CREATED, scenarioState(position));
        assertThrows(EntityNotFoundException.class, () -> calculations.calculateHypotheticalTrade(owner, position.tradeId()));
    }

    @Test
    void missingTradeIdIsResolvedByScenarioAndIsin() {
        Position position = position(true);
        markWaiting(position, Duration.ZERO);

        calculations.handleParsingResult(new ParsingResult(null, null, position.code(), ParsingResult.Status.FAILED, null, null));
        calculations.handleParsingResult(new ParsingResult(UUID.randomUUID(), null, position.code(),
                ParsingResult.Status.FAILED, null, null));
        assertState(position, PARSING, Scenario.ScenarioStatus.PARSING);

        calculations.handleParsingResult(new ParsingResult(position.scenarioId(), null, position.code(),
                ParsingResult.Status.SUCCESS, null, null));
        assertState(position, FAILED, Scenario.ScenarioStatus.CALCULATED);
        assertEquals("Instrument cannot be parsed", trade(position).getCalculationError());
    }

    @Test
    void invalidSnapshotFailsJustTheCalculation() {
        Position position = position(true);
        markWaiting(position, Duration.ZERO);
        var invalid = new ParsingResult.InstrumentSnapshot(UUID.randomUUID(), "STOCK", position.code(),
                position.code(), null, null, null, null, Instant.now(), mapper.createObjectNode());

        calculations.handleParsingResult(success(position, invalid));

        assertState(position, FAILED, Scenario.ScenarioStatus.CALCULATED);
        assertTrue(trade(position).getCalculationError().contains("only for bonds"));
        assertNull(results.findById(position.metricId()));
    }

    @Test
    void redisHitCalculatesWithoutPublishingARequest() throws IOException {
        Position position = position(true);
        var snapshot = snapshot(position);
        cache.put(position.code(), snapshot);

        calculations.calculateHypotheticalTrade(owner, position.tradeId());

        assertCalculated(position, snapshot);
        verifyNoInteractions(producer);
    }

    @Test
    void noSelectedMetricsCompletesWithoutRequestingMarketData() {
        Position position = position(false);

        calculations.calculateScenario(owner, position.scenarioId());

        assertState(position, CALCULATED, Scenario.ScenarioStatus.CALCULATED);
        verifyNoInteractions(producer);
    }

    @Test
    void synchronousBrokerFailureEndsPendingCalculation() {
        Position position = position(true);
        when(producer.sendParsingRequest(any())).thenThrow(new IllegalStateException("channel closed"));

        calculations.calculateHypotheticalTrade(owner, position.tradeId());

        assertState(position, FAILED, Scenario.ScenarioStatus.CALCULATED);
        assertTrue(trade(position).getCalculationError().contains("channel closed"));
    }

    @Test
    void negativeAcknowledgementEndsPendingCalculation() throws InterruptedException {
        Position position = position(true);
        when(producer.sendParsingRequest(any())).thenReturn(CompletableFuture.failedFuture(new IllegalStateException()));

        calculations.calculateScenario(owner, position.scenarioId());

        long deadline = System.nanoTime() + Duration.ofSeconds(10).toNanos();
        while (trade(position).getCalculationStatus() == PARSING && System.nanoTime() < deadline) {
            Thread.sleep(50);
        }
        assertState(position, FAILED, Scenario.ScenarioStatus.CALCULATED);
        assertTrue(trade(position).getCalculationError().contains("IllegalStateException"));
    }

    private Position position(boolean withMetric) {
        return QuarkusTransaction.requiringNew().call(() -> {
            Scenario scenario = Scenario.builder().ownerId(owner).name("Lifecycle " + UUID.randomUUID())
                    .status(Scenario.ScenarioStatus.CREATED).build();
            scenarios.persist(scenario);
            HypotheticalTrade trade = HypotheticalTrade.builder().scenario(scenario)
                    .isin(CODE)
                    .positionSize(2).build();
            trades.persist(trade);
            RiskMetric metric = RiskMetric.builder().hypotheticalTrade(trade).type(RiskMetric.Type.DV01).build();
            if (withMetric) {
                metrics.persist(metric);
            }
            return new Position(scenario.getId(), trade.getId(), metric.getId(), trade.getIsin());
        });
    }

    private void markWaiting(Position position, Duration age) {
        QuarkusTransaction.requiringNew().run(() -> {
            trades.findById(position.tradeId()).markParsingRequested(Instant.now().minus(age));
            scenarios.findById(position.scenarioId()).setStatus(Scenario.ScenarioStatus.PARSING);
        });
    }

    private HypotheticalTrade trade(Position position) {
        return QuarkusTransaction.requiringNew().call(() -> trades.findById(position.tradeId()));
    }

    private Scenario.ScenarioStatus scenarioState(Position position) {
        return QuarkusTransaction.requiringNew().call(() -> scenarios.findById(position.scenarioId()).getStatus());
    }

    private void assertState(Position position, HypotheticalTrade.CalculationStatus status, Scenario.ScenarioStatus scenario) {
        assertEquals(status, trade(position).getCalculationStatus());
        assertEquals(scenario, scenarioState(position));
    }

    private void assertCalculated(Position position, ParsingResult.InstrumentSnapshot snapshot) {
        assertState(position, CALCULATED, Scenario.ScenarioStatus.CALCULATED);
        var result = results.findById(position.metricId());
        assertNotNull(result);
        assertEquals(snapshot.id(), result.getInstrumentSnapshotId());
        assertEquals(-0.629052, result.getCalculatedRiskMetric().doubleValue(), 1e-6);
    }

    private ParsingResult.InstrumentSnapshot snapshot(Position position) throws IOException {
        try (var stream = getClass().getResourceAsStream("/bond/SU26238RMFS4.json")) {
            return new ParsingResult.InstrumentSnapshot(UUID.randomUUID(), "BOND", position.code(),
                    position.code(), "TQOB", "OFZ", "OFZ", "MOEX", Instant.now(), mapper.readTree(stream));
        }
    }

    private static ParsingResult success(Position position, ParsingResult.InstrumentSnapshot snapshot) {
        return new ParsingResult(position.scenarioId(), position.tradeId(), position.code(),
                ParsingResult.Status.SUCCESS, null, snapshot);
    }

    private static ParsingResult failure(Position position, String error) {
        return new ParsingResult(position.scenarioId(), position.tradeId(), position.code(),
                ParsingResult.Status.FAILED, error, null);
    }

    private record Position(UUID scenarioId, UUID tradeId, UUID metricId, String code) {
    }
}
