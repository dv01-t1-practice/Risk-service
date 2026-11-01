package team.anonyms.dv01.riskservice.dto.service.calculatedriskmetric;

import team.anonyms.dv01.riskservice.entity.RiskMetric;

import java.math.BigDecimal;

public record RiskMetricCalculationResultServiceDto(
        RiskMetric.Type type,
        BigDecimal calculatedRiskMetric,
        RiskMetricResultDetails riskMetricResultDetails
) {
}