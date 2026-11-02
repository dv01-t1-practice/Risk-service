package team.anonyms.stockcalculator.riskmetricservice.dto.controller.hypotheticaltrade;

import team.anonyms.stockcalculator.riskmetricservice.dto.controller.calculatedriskmetric.RiskMetricCalculationResultControllerDto;

import java.time.Instant;
import java.util.UUID;

public record HypotheticalTradeResultControllerDto(
        UUID instrumentSnapshotId,
        Instant calculatedAt,
        RiskMetricCalculationResultControllerDto calculatedRiskMetric
) {
}
