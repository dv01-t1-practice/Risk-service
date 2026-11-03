package team.anonyms.stockcalculator.riskmetricservice.dto.service.riskmetric;

import team.anonyms.stockcalculator.riskmetricservice.entity.RiskMetric;

import java.util.UUID;

public record RiskMetricServiceDto(
        UUID id,
        RiskMetric.Type riskMetric
) {
}
