package team.anonyms.dv01.riskservice.dto.service.hypotheticaltrade;

import team.anonyms.dv01.riskservice.dto.service.calculatedriskmetric.RiskMetricCalculationResultServiceDto;

import java.time.Instant;
import java.util.UUID;

public record HypotheticalTradeResultServiceDto(
        UUID instrumentSnapshotId,
        Instant calculatedAt,
        RiskMetricCalculationResultServiceDto calculatedRiskMetric
) {
}
