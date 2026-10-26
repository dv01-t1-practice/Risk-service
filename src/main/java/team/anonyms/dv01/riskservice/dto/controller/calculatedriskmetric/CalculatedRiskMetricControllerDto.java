package team.anonyms.dv01.riskservice.dto.controller.calculatedriskmetric;

import java.math.BigDecimal;
import java.time.Instant;

public record CalculatedRiskMetricControllerDto(
        BigDecimal currentFairValueRubles,
        BigDecimal fixRateToRubles,
        Instant fixRateAsOf,
        BigDecimal appliedConvexity,
        String resultCurrency,
        BigDecimal calculatedRiskMetric
) {
}
