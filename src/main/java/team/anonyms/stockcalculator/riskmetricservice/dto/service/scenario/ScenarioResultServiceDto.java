package team.anonyms.stockcalculator.riskmetricservice.dto.service.scenario;

import team.anonyms.stockcalculator.riskmetricservice.dto.service.hypotheticaltrade.HypotheticalTradeResultServiceDto;

import java.util.List;
import java.util.UUID;

public record ScenarioResultServiceDto(
        UUID scenarioId,
        List<RiskMetricResultsForHypotheticalTradeServiceDto> scenarioRiskMetrics
) {
    public record RiskMetricResultsForHypotheticalTradeServiceDto(
            UUID hypotheticalTradeId,
            List<HypotheticalTradeResultServiceDto> hypotheticalTradeResults
    ) {}
}
