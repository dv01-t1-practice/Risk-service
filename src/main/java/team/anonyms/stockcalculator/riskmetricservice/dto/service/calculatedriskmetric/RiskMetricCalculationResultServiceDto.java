package team.anonyms.stockcalculator.riskmetricservice.dto.service.calculatedriskmetric;

import team.anonyms.stockcalculator.riskmetricservice.entity.RiskMetric;

import java.math.BigDecimal;

public record RiskMetricCalculationResultServiceDto(
        RiskMetric.Type type,
        BigDecimal calculatedRiskMetric,
        RiskMetricResultDetails riskMetricResultDetails
) {
}