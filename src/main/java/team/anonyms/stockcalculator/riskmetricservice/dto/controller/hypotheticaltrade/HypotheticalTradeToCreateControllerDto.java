package team.anonyms.stockcalculator.riskmetricservice.dto.controller.hypotheticaltrade;

import team.anonyms.stockcalculator.riskmetricservice.entity.RiskMetric;

import java.util.List;

public record HypotheticalTradeToCreateControllerDto(
        String isin,
        Integer positionSize,
        List<RiskMetric.Type> riskMetrics
) {
}
