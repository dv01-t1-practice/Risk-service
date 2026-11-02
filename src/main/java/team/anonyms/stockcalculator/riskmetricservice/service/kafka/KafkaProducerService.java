package team.anonyms.stockcalculator.riskmetricservice.service.kafka;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.persistence.EntityNotFoundException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.eclipse.microprofile.reactive.messaging.Channel;
import org.eclipse.microprofile.reactive.messaging.Emitter;
import team.anonyms.stockcalculator.riskmetricservice.dto.service.kafka.ParsingRequest;
import team.anonyms.stockcalculator.riskmetricservice.entity.HypotheticalTrade;
import team.anonyms.stockcalculator.riskmetricservice.entity.RiskMetric;
import team.anonyms.stockcalculator.riskmetricservice.repository.HypotheticalTradeRepository;
import team.anonyms.stockcalculator.riskmetricservice.repository.RiskMetricRepository;
import team.anonyms.stockcalculator.riskmetricservice.service.HypotheticalTradeService;
import team.anonyms.stockcalculator.riskmetricservice.service.ScenarioService;

import java.util.UUID;

@Slf4j
@RequiredArgsConstructor
@ApplicationScoped
public class KafkaProducerService {
    private final ScenarioService scenarioService;
    private final HypotheticalTradeService hypotheticalTradeService;
    private final HypotheticalTradeRepository hypotheticalTradeRepository;
    private final RiskMetricRepository riskMetricRepository;

    @Inject
    @Channel("parsing-requests")
    private Emitter<ParsingRequest> parsingRequestEmitter;

    public void calculateRiskMetricForHypotheticalTrade(UUID userId, UUID hypotheticalTradeId) {
        HypotheticalTrade hypotheticalTrade = hypotheticalTradeRepository.findById(hypotheticalTradeId);

        if (hypotheticalTrade == null) {
            throw new EntityNotFoundException("HypotheticalTrade is not found; id=" + hypotheticalTradeId);
        }

        scenarioService.validateUserOnIdorAndReturnScenario(userId, hypotheticalTrade.getScenario().getId());

        sendParsingRequest(
                new ParsingRequest(
                        hypotheticalTrade.getScenario().getId(),
                        hypotheticalTrade.getIsin(),
                        riskMetricRepository.findAllRiskMetricsByHypotheticalTrade(hypotheticalTrade)
                                .stream().map(RiskMetric::getType).toList()
                )
        );
    }

    public void calculateRiskMetricForScenario(UUID userId, UUID scenarioId) {
        scenarioService.validateUserOnIdorAndReturnScenario(userId, scenarioId);
        // TODO: fix N+1 problem. Dramatically bad asymptotic here
        hypotheticalTradeService.getAllHypotheticalTradesByScenarioId(userId, scenarioId).forEach(
                hypotheticalTrade -> calculateRiskMetricForHypotheticalTrade(userId, hypotheticalTrade.id())
        );
    }

    private void sendParsingRequest(ParsingRequest parsingRequest) {
        parsingRequestEmitter.send(parsingRequest);
    }
}
