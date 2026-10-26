package team.anonyms.dv01.riskservice.dto.service.calculatedriskmetric;

import java.math.BigDecimal;
import java.time.Instant;

public record CalculatedRiskMetricServiceDto(
        BigDecimal currentFairValueRubles,
        BigDecimal fixRateToRubles,
        Instant fixRateAsOf,
        BigDecimal appliedConvexity,
        String resultCurrency,
        BigDecimal calculatedRiskMetric
) {
}
