package team.anonyms.dv01.riskservice.dto.controller.hypotheticaltrade;

import team.anonyms.dv01.riskservice.dto.controller.calculatedriskmetric.RiskMetricCalculationResultControllerDto;

import java.time.Instant;
import java.util.UUID;

public record HypotheticalTradeResultControllerDto(
        UUID instrumentSnapshotId,
        Instant calculatedAt,
        RiskMetricCalculationResultControllerDto calculatedRiskMetric
) {
}
