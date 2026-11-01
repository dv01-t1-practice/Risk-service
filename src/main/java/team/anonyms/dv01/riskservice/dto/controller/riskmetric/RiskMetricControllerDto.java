package team.anonyms.dv01.riskservice.dto.controller.riskmetric;

import team.anonyms.dv01.riskservice.entity.RiskMetric;

import java.util.UUID;

public record RiskMetricControllerDto(
        UUID id,
        RiskMetric.Type riskMetric
) {
}
