package team.anonyms.dv01.riskservice.dto.controller.hypotheticaltrade;

import team.anonyms.dv01.riskservice.dto.controller.calculatedriskmetric.CalculatedRiskMetricControllerDto;
import team.anonyms.dv01.riskservice.entity.HypotheticalTrade;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

public record HypotheticalTradeResultControllerDto(
        UUID id,
        String instrumentName,
        String isin,
        BigDecimal positionSize,
        HypotheticalTrade.RiskMetricType riskMetric,
        Instant calculatedAt,
        CalculatedRiskMetricControllerDto calculatedRiskMetric
) {
}
