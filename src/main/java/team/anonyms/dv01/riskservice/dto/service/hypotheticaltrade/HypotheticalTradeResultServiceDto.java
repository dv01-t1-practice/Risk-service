package team.anonyms.dv01.riskservice.dto.service.hypotheticaltrade;

import team.anonyms.dv01.riskservice.dto.service.calculatedriskmetric.CalculatedRiskMetricServiceDto;
import team.anonyms.dv01.riskservice.entity.HypotheticalTrade;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

public record HypotheticalTradeResultServiceDto(
        UUID id,
        String instrumentName,
        String isin,
        BigDecimal positionSize,
        HypotheticalTrade.RiskMetricType riskMetric,
        Instant calculatedAt,
        CalculatedRiskMetricServiceDto calculatedRiskMetric
) {
}
