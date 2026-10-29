package team.anonyms.dv01.riskservice.dto.service.hypotheticaltrade;

import team.anonyms.dv01.riskservice.entity.HypotheticalTrade;

import java.math.BigDecimal;
import java.util.UUID;

public record HypotheticalTradeServiceDto(
        UUID id,
        String isin,
        BigDecimal positionSize,
        HypotheticalTrade.RiskMetricType riskMetric
) {
}
