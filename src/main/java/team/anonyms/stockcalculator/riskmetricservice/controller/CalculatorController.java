package team.anonyms.stockcalculator.riskmetricservice.controller;

import jakarta.ws.rs.BadRequestException;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.HeaderParam;
import jakarta.ws.rs.POST;
import jakarta.ws.rs.Path;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.jboss.resteasy.reactive.ResponseStatus;
import org.jboss.resteasy.reactive.RestPath;
import team.anonyms.stockcalculator.riskmetricservice.dto.controller.hypotheticaltrade.HypotheticalTradeResultControllerDto;
import team.anonyms.stockcalculator.riskmetricservice.dto.controller.scenario.ScenarioResultControllerDto;
import team.anonyms.stockcalculator.riskmetricservice.mapper.HypotheticalTradeMapper;
import team.anonyms.stockcalculator.riskmetricservice.mapper.ScenarioMapper;
import team.anonyms.stockcalculator.riskmetricservice.service.RiskMetricCalculationService;
import team.anonyms.stockcalculator.riskmetricservice.service.RiskMetricService;

import java.util.List;
import java.util.UUID;

@Slf4j
@RequiredArgsConstructor
@Path("/calculator")
public class CalculatorController {
    private final RiskMetricService riskMetricService;
    private final RiskMetricCalculationService riskMetricCalculationService;
    private final HypotheticalTradeMapper hypotheticalTradeMapper;
    private final ScenarioMapper scenarioMapper;

    @GET
    @Path("/result/risk-metric/scenario/{scenarioId}")
    @ResponseStatus(200)
    public ScenarioResultControllerDto getCalculationResultByScenarioId(
            @HeaderParam("X-User-Id") UUID userId,
            @RestPath UUID scenarioId
    ) {
        log.atInfo()
                .setMessage("API endpoint is called")
                .addKeyValue("API endpoint", "GET /calculator/result/risk-metric/scenario/{scenarioId}")
                .addKeyValue("userId", userId)
                .addKeyValue("scenarioId", scenarioId)
                .log();

        return scenarioMapper.scenarioResultServiceToControllerDto(
                riskMetricService.getAllResultsByScenarioId(userId, scenarioId)
        );
    }

    @GET
    @Path("/result/risk-metric/hypothetical-trade/{hypotheticalTradeId}")
    @ResponseStatus(200)
    public List<HypotheticalTradeResultControllerDto> getCalculationResultByHypotheticalTradeId(
            @HeaderParam("X-User-Id") UUID userId,
            @RestPath UUID hypotheticalTradeId
    ) {
        log.atInfo()
                .setMessage("API endpoint is called")
                .addKeyValue("API endpoint", "GET /calculator/result/risk-metric/hypothetical-trade/{hypotheticalTradeId}")
                .addKeyValue("userId", userId)
                .addKeyValue("hypotheticalTradeId", hypotheticalTradeId)
                .log();

        return riskMetricService.getAllResultsByHypotheticalTradeId(userId, hypotheticalTradeId)
                .stream().map(hypotheticalTradeMapper::hypotheticalTradeResultServiceToControllerDto).toList();
    }

    @POST
    @Path("/hypothetical-trade")
    @ResponseStatus(202)
    public void calculateRiskMetricsForHypotheticalTrade(
            @HeaderParam("X-User-Id") UUID userId,
            UUID hypotheticalTradeId
    ) {
        log.atInfo()
                .setMessage("API endpoint is called")
                .addKeyValue("API endpoint", "POST /calculator/hypothetical-trade")
                .addKeyValue("userId", userId)
                .addKeyValue("hypotheticalTradeId", hypotheticalTradeId)
                .log();

        riskMetricCalculationService.calculateHypotheticalTrade(
                userId,
                requireIdInBody(hypotheticalTradeId, "hypotheticalTradeId")
        );
    }

    @POST
    @Path("/scenario")
    @ResponseStatus(202)
    public void calculateRiskMetricsFroScenario(@HeaderParam("X-User-Id") UUID userId, UUID scenarioId) {
        log.atInfo()
                .setMessage("API endpoint is called")
                .addKeyValue("API endpoint", "POST /calculator/scenario")
                .addKeyValue("userId", userId)
                .addKeyValue("scenarioId", scenarioId)
                .log();

        riskMetricCalculationService.calculateScenario(userId, requireIdInBody(scenarioId, "scenarioId"));
    }

    /**
     * @throws BadRequestException if the body is empty or null: the ID is the whole body, as a JSON string
     */
    private static UUID requireIdInBody(UUID id, String name) {
        if (id == null) {
            throw new BadRequestException(
                    "Body must be " + name + " as a JSON string, e.g. \"3fa85f64-5717-4562-b3fc-2c963f66afa6\""
            );
        }

        return id;
    }
}
