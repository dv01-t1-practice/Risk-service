package team.anonyms.dv01.riskservice.dto.service.riskmetric;

import team.anonyms.dv01.riskservice.entity.RiskMetric;

import java.util.UUID;

public record RiskMetricServiceDto(
        UUID id,
        RiskMetric.Type riskMetric
) {
}
