package team.anonyms.stockcalculator.riskmetricservice.dto.controller.scenario;

import team.anonyms.stockcalculator.riskmetricservice.dto.controller.hypotheticaltrade.HypotheticalTradeResultControllerDto;

import java.util.List;
import java.util.UUID;

public record ScenarioResultControllerDto(
        UUID scenarioId,
        List<RiskMetricResultsForHypotheticalTradeControllerDto> scenarioRiskMetrics
) {
    public record RiskMetricResultsForHypotheticalTradeControllerDto(
            UUID hypotheticalTradeId,
            List<HypotheticalTradeResultControllerDto> hypotheticalTradeResults
    ) {}
}