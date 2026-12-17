package team.anonyms.stockcalculator.riskmetricservice.controller;

import jakarta.ws.rs.PUT;
import jakarta.ws.rs.Path;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.jboss.resteasy.reactive.ResponseStatus;
import org.jboss.resteasy.reactive.RestHeader;
import org.jboss.resteasy.reactive.RestQuery;
import team.anonyms.stockcalculator.riskmetricservice.dto.controller.riskmetric.RiskMetricControllerDto;
import team.anonyms.stockcalculator.riskmetricservice.entity.RiskMetric;
import team.anonyms.stockcalculator.riskmetricservice.mapper.RiskMetricMapper;
import team.anonyms.stockcalculator.riskmetricservice.service.RiskMetricService;
import team.anonyms.stockcalculator.riskmetricservice.validation.InputValidator;

import java.util.List;
import java.util.UUID;

@Slf4j
@RequiredArgsConstructor
@Path("/risk-metric")
public class RiskMetricController {
    private final RiskMetricService riskMetricService;
    private final RiskMetricMapper riskMetricMapper;

    @PUT
    @ResponseStatus(200) // TODO: change to 205
    public List<RiskMetricControllerDto> updateRiskMetricsByHypotheticalTradeId(
            @RestHeader("X-User-Id") UUID userId,
            @RestQuery UUID hypotheticalTradeId,
            List<RiskMetric.Type> rickMetricsToUpdate
    ) {
        log.atInfo()
                .setMessage("API endpoint is called")
                .addKeyValue("API endpoint", "PUT /risk-metric?hypotheticalTradeId=")
                .addKeyValue("userId", userId)
                .addKeyValue("hypotheticalTradeId", hypotheticalTradeId)
                .addKeyValue("riskMetricsToUpdate", rickMetricsToUpdate)
                .log();

        return riskMetricMapper.riskMetricListServiceToControllerDto(
                riskMetricService.updateRiskMetricsByHypotheticalTradeId(
                        userId,
                        InputValidator.requireQueryId(hypotheticalTradeId, "hypotheticalTradeId"),
                        InputValidator.riskMetricsToUpdate(rickMetricsToUpdate)
                )
        );
    }
}
