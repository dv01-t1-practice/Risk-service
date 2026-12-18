package team.anonyms.stockcalculator.riskmetricservice.service.kafka;

import io.smallrye.reactive.messaging.annotations.Blocking;
import jakarta.enterprise.context.ApplicationScoped;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.eclipse.microprofile.reactive.messaging.Incoming;
import team.anonyms.stockcalculator.riskmetricservice.dto.service.kafka.ParsingResult;
import team.anonyms.stockcalculator.riskmetricservice.service.RiskMetricCalculationService;

@Slf4j
@RequiredArgsConstructor
@ApplicationScoped
public class KafkaConsumerService {
    private final RiskMetricCalculationService riskMetricCalculationService;

    /**
     * Calculation uses the database, so it runs on a worker thread instead of the Kafka I/O thread
     */
    @Incoming("parsing-results")
    @Blocking
    public void consumeParsingResult(ParsingResult parsingResult) {
        if (parsingResult == null) {
            log.atWarn().setMessage("Empty or malformed parsing result is skipped").log();
            return;
        }

        log.atInfo()
                .setMessage("Parsing result is received")
                .addKeyValue("hypotheticalTradeId", parsingResult.hypotheticalTradeId())
                .addKeyValue("isin", parsingResult.isin())
                .addKeyValue("status", parsingResult.status())
                .log();

        try {
            riskMetricCalculationService.handleParsingResult(parsingResult);
        } catch (RuntimeException e) {
            log.atError()
                    .setMessage("Risk metrics cannot be calculated")
                    .addKeyValue("hypotheticalTradeId", parsingResult.hypotheticalTradeId())
                    .addKeyValue("isin", parsingResult.isin())
                    .setCause(e)
                    .log();
        }
    }
}
