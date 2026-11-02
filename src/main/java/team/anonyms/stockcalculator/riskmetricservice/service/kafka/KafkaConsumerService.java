package team.anonyms.stockcalculator.riskmetricservice.service.kafka;

import jakarta.enterprise.context.ApplicationScoped;
import lombok.RequiredArgsConstructor;
import org.eclipse.microprofile.reactive.messaging.Incoming;
import team.anonyms.stockcalculator.riskmetricservice.dto.service.kafka.ParsingResult;
import team.anonyms.stockcalculator.riskmetricservice.service.CalculatorService;

@RequiredArgsConstructor
@ApplicationScoped
public class KafkaConsumerService {
    private final CalculatorService calculatorService;

    @Incoming("parsing-results")
    public void consumeParsingResult(ParsingResult parsingResult) {
        calculatorService.calculateRiskMetric(parsingResult);
    }
}
