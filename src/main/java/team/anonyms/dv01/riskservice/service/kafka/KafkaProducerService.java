package team.anonyms.dv01.riskservice.service.kafka;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.persistence.EntityNotFoundException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.eclipse.microprofile.reactive.messaging.Channel;
import org.eclipse.microprofile.reactive.messaging.Emitter;
import team.anonyms.dv01.riskservice.dto.service.kafka.ParsingRequest;
import team.anonyms.dv01.riskservice.entity.HypotheticalTrade;
import team.anonyms.dv01.riskservice.entity.RiskMetric;
import team.anonyms.dv01.riskservice.repository.HypotheticalTradeRepository;
import team.anonyms.dv01.riskservice.repository.RiskMetricRepository;
import team.anonyms.dv01.riskservice.service.ScenarioService;

import java.util.UUID;

@Slf4j
@RequiredArgsConstructor
@ApplicationScoped
public class KafkaProducerService {
    private final ScenarioService scenarioService;
    private final HypotheticalTradeRepository hypotheticalTradeRepository;
    private final RiskMetricRepository riskMetricRepository;

    @Inject
    @Channel("parsing-requests")
    private Emitter<ParsingRequest> parsingRequestEmitter;

    public void calculate(UUID userId, UUID hypotheticalTradeId) {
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

    private void sendParsingRequest(ParsingRequest parsingRequest) {
        parsingRequestEmitter.send(parsingRequest);
    }
}
