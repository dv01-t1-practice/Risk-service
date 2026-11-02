package team.anonyms.stockcalculator.riskmetricservice.dto.service.hypotheticaltrade;

import team.anonyms.stockcalculator.riskmetricservice.entity.RiskMetric;

import java.util.List;

public record HypotheticalTradeToCreateServiceDto(
        String isin,
        Integer positionSize,
        List<RiskMetric.Type> riskMetrics
) {
}
