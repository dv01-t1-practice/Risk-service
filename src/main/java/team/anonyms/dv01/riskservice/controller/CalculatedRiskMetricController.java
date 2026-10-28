package team.anonyms.dv01.riskservice.controller;

import jakarta.ws.rs.HeaderParam;
import jakarta.ws.rs.POST;
import jakarta.ws.rs.Path;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.jboss.resteasy.reactive.ResponseStatus;
import org.jboss.resteasy.reactive.RestPath;
import team.anonyms.dv01.riskservice.service.kafka.KafkaProducerService;

import java.util.UUID;

@Slf4j
@RequiredArgsConstructor
@Path("/calculator")
public class CalculatedRiskMetricController {
    private final KafkaProducerService kafkaProducerService;

    @POST
    @Path("/{hypotheticalTradeId}")
    @ResponseStatus(202)
    public void calculate(@HeaderParam("X-User-Id") UUID userId, @RestPath UUID hypotheticalTradeId) {
        log.atInfo()
                .setMessage("API endpoint is called")
                .addKeyValue("API endpoint", "POST /calculator/{hypotheticalTradeId}")
                .addKeyValue("userId", userId)
                .addKeyValue("hypotheticalTradeId", hypotheticalTradeId)
                .log();

        kafkaProducerService.calculate(userId, hypotheticalTradeId);
    }

}
