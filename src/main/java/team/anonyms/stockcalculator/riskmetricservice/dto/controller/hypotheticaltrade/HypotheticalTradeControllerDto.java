package team.anonyms.stockcalculator.riskmetricservice.dto.controller.hypotheticaltrade;

import team.anonyms.stockcalculator.riskmetricservice.entity.HypotheticalTrade;
import team.anonyms.stockcalculator.riskmetricservice.entity.RiskMetric;

import java.util.List;
import java.util.UUID;

/**
 * @param calculationError why the trade is FAILED, e.g. its instrument is not found on MOEX; {@code null} otherwise
 */
public record HypotheticalTradeControllerDto(
        UUID id,
        String isin,
        Integer positionSize,
        List<RiskMetric.Type> type,
        HypotheticalTrade.CalculationStatus calculationStatus,
        String calculationError
) {
}
