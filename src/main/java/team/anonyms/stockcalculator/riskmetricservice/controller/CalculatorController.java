package team.anonyms.stockcalculator.riskmetricservice.controller;

import jakarta.ws.rs.GET;
import jakarta.ws.rs.HeaderParam;
import jakarta.ws.rs.POST;
import jakarta.ws.rs.Path;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.jboss.resteasy.reactive.ResponseStatus;
import org.jboss.resteasy.reactive.RestPath;
import org.jboss.resteasy.reactive.RestQuery;
import team.anonyms.stockcalculator.riskmetricservice.dto.controller.hypotheticaltrade.HypotheticalTradeResultControllerDto;
import team.anonyms.stockcalculator.riskmetricservice.mapper.HypotheticalTradeMapper;
import team.anonyms.stockcalculator.riskmetricservice.service.RiskMetricService;
import team.anonyms.stockcalculator.riskmetricservice.service.kafka.KafkaProducerService;

import java.util.List;
import java.util.UUID;

@Slf4j
@RequiredArgsConstructor
@Path("/calculator")
public class CalculatorController {
    private final RiskMetricService riskMetricService;
    private final KafkaProducerService kafkaProducerService;
    private final HypotheticalTradeMapper hypotheticalTradeMapper;

    @GET
    @Path("/result")
    @ResponseStatus(200)
    public List<HypotheticalTradeResultControllerDto> getCalculationResultByHypotheticalTradeId(
            @HeaderParam("X-User-Id") UUID userId,
            @RestQuery UUID hypotheticalTradeId
    ) {
        log.atInfo()
                .setMessage("API endpoint is called")
                .addKeyValue("API endpoint", "GET /hypothetical-trade/result")
                .addKeyValue("userId", userId)
                .addKeyValue("scenarioId", hypotheticalTradeId)
                .log();

        return riskMetricService.getAllResultsByHypotheticalTradeId(userId, hypotheticalTradeId)
                .stream().map(hypotheticalTradeMapper::hypotheticalTradeResultServiceToControllerDto).toList();
    }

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
