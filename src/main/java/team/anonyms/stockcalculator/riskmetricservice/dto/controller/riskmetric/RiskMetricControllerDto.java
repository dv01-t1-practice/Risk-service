package team.anonyms.stockcalculator.riskmetricservice.dto.controller.riskmetric;

import team.anonyms.stockcalculator.riskmetricservice.entity.RiskMetric;

import java.util.UUID;

public record RiskMetricControllerDto(
        UUID id,
        RiskMetric.Type riskMetric
) {
}
