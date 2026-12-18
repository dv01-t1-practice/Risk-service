package team.anonyms.stockcalculator.riskmetricservice.service.kafka;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import lombok.extern.slf4j.Slf4j;
import org.eclipse.microprofile.reactive.messaging.Channel;
import org.eclipse.microprofile.reactive.messaging.Emitter;
import team.anonyms.stockcalculator.riskmetricservice.dto.service.kafka.ParsingRequest;

import java.util.concurrent.CompletionStage;

@Slf4j
@ApplicationScoped
public class KafkaProducerService {
    @Inject
    @Channel("parsing-requests")
    Emitter<ParsingRequest> parsingRequestEmitter;

    /**
     * @return completed when Kafka has received the request; failed if it cannot be sent
     */
    public CompletionStage<Void> sendParsingRequest(ParsingRequest parsingRequest) {
        log.atInfo()
                .setMessage("Parsing request is sent")
                .addKeyValue("scenarioId", parsingRequest.scenarioId())
                .addKeyValue("hypotheticalTradeId", parsingRequest.hypotheticalTradeId())
                .addKeyValue("isin", parsingRequest.isin())
                .log();

        return parsingRequestEmitter.send(parsingRequest);
    }
}
