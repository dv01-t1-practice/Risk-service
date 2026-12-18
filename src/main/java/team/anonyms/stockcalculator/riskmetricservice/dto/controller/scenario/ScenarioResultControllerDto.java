package team.anonyms.stockcalculator.riskmetricservice.dto.controller.scenario;

import team.anonyms.stockcalculator.riskmetricservice.dto.controller.hypotheticaltrade.HypotheticalTradeResultControllerDto;
import team.anonyms.stockcalculator.riskmetricservice.entity.HypotheticalTrade;
import team.anonyms.stockcalculator.riskmetricservice.entity.Scenario;

import java.util.List;
import java.util.UUID;

/**
 * Calculation is asynchronous: after {@code POST /calculator/scenario} the results are polled until {@code status} is
 * not PARSING
 *
 * @param status PARSING while a snapshot of any instrument is awaited, so the results are not final yet
 */
public record ScenarioResultControllerDto(
        UUID scenarioId,
        Scenario.ScenarioStatus status,
        List<RiskMetricResultsForHypotheticalTradeControllerDto> scenarioRiskMetrics
) {
    /**
     * @param calculationError why the trade is FAILED, e.g. MOEX is unavailable; {@code null} otherwise
     * @param hypotheticalTradeResults results of the latest successful calculation; they are current only if the
     *                                 trade is CALCULATED
     */
    public record RiskMetricResultsForHypotheticalTradeControllerDto(
            UUID hypotheticalTradeId,
            HypotheticalTrade.CalculationStatus calculationStatus,
            String calculationError,
            List<HypotheticalTradeResultControllerDto> hypotheticalTradeResults
    ) {}
}
