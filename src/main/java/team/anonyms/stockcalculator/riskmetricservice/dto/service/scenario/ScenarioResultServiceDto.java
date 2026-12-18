package team.anonyms.stockcalculator.riskmetricservice.dto.service.scenario;

import team.anonyms.stockcalculator.riskmetricservice.dto.service.hypotheticaltrade.HypotheticalTradeResultServiceDto;
import team.anonyms.stockcalculator.riskmetricservice.entity.HypotheticalTrade;
import team.anonyms.stockcalculator.riskmetricservice.entity.Scenario;

import java.util.List;
import java.util.UUID;

/**
 * @param status PARSING while a snapshot of any instrument is awaited, so the results are not final yet
 */
public record ScenarioResultServiceDto(
        UUID scenarioId,
        Scenario.ScenarioStatus status,
        List<RiskMetricResultsForHypotheticalTradeServiceDto> scenarioRiskMetrics
) {
    /**
     * @param calculationError why the trade is FAILED; {@code null} otherwise
     * @param hypotheticalTradeResults results of the latest successful calculation; they are current only if the
     *                                 trade is CALCULATED
     */
    public record RiskMetricResultsForHypotheticalTradeServiceDto(
            UUID hypotheticalTradeId,
            HypotheticalTrade.CalculationStatus calculationStatus,
            String calculationError,
            List<HypotheticalTradeResultServiceDto> hypotheticalTradeResults
    ) {}
}
