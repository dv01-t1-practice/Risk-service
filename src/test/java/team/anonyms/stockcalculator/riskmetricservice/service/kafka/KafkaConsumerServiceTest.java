package team.anonyms.stockcalculator.riskmetricservice.service.kafka;

import org.junit.jupiter.api.Test;
import team.anonyms.stockcalculator.riskmetricservice.dto.service.kafka.ParsingResult;
import team.anonyms.stockcalculator.riskmetricservice.service.RiskMetricCalculationService;

import java.util.UUID;

import static org.mockito.Mockito.*;

class KafkaConsumerServiceTest {
    private final RiskMetricCalculationService calculations = mock(RiskMetricCalculationService.class);
    private final KafkaConsumerService consumer = new KafkaConsumerService(calculations);

    @Test
    void skipsMalformedMessages() {
        consumer.consumeParsingResult(null);
        verifyNoInteractions(calculations);
    }

    @Test
    void processingErrorDoesNotPreventDeliveryOfNextResult() {
        ParsingResult first = failedResult();
        ParsingResult second = failedResult();
        doThrow(new IllegalStateException("Calculation failed")).when(calculations).handleParsingResult(first);

        consumer.consumeParsingResult(first);
        consumer.consumeParsingResult(second);

        var order = inOrder(calculations);
        order.verify(calculations).handleParsingResult(first);
        order.verify(calculations).handleParsingResult(second);
        verifyNoMoreInteractions(calculations);
    }

    private static ParsingResult failedResult() {
        return new ParsingResult(UUID.randomUUID(), UUID.randomUUID(), "RU000A1038V6",
                ParsingResult.Status.FAILED, "Market unavailable", null);
    }
}
