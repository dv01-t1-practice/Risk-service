package team.anonyms.dv01.riskservice.service.kafka;

import jakarta.enterprise.context.ApplicationScoped;
import lombok.RequiredArgsConstructor;
import org.eclipse.microprofile.reactive.messaging.Incoming;
import team.anonyms.dv01.riskservice.dto.service.kafka.ParsingResult;
import team.anonyms.dv01.riskservice.service.CalculatedRiskMetricService;

@RequiredArgsConstructor
@ApplicationScoped
public class KafkaConsumerService {
    private final CalculatedRiskMetricService calculatedRiskMetricService;

    @Incoming("parsing-results")
    public void consumeParsingResult(ParsingResult parsingResult) {
        calculatedRiskMetricService.calculateRiskMetric(parsingResult);
    }
}
