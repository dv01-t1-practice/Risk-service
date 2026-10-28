package team.anonyms.dv01.riskservice.dto.controller.calculatedriskmetric;

import java.math.BigDecimal;

public record CalculatedRiskMetricControllerDto(
        BigDecimal currentFairValueRubles,
        BigDecimal appliedConvexity,
        BigDecimal calculatedRiskMetric
) {
}