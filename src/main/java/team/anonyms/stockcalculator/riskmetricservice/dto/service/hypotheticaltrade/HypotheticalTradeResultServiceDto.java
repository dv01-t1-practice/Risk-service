package team.anonyms.stockcalculator.riskmetricservice.dto.service.hypotheticaltrade;

import team.anonyms.stockcalculator.riskmetricservice.dto.service.calculatedriskmetric.RiskMetricCalculationResultServiceDto;

import java.time.Instant;
import java.util.UUID;

public record HypotheticalTradeResultServiceDto(
        UUID instrumentSnapshotId,
        Instant calculatedAt,
        RiskMetricCalculationResultServiceDto calculatedRiskMetric
) {
}
