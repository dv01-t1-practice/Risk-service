package team.anonyms.dv01.riskservice.dto.service.calculatedriskmetric;

import java.math.BigDecimal;

public record CalculatedRiskMetricServiceDto(
        BigDecimal currentFairValueRubles,
        BigDecimal appliedConvexity,
        BigDecimal calculatedRiskMetric
) {
}