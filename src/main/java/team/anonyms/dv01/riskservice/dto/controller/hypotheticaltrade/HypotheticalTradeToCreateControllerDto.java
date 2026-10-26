package team.anonyms.dv01.riskservice.dto.controller.hypotheticaltrade;

import team.anonyms.dv01.riskservice.entity.HypotheticalTrade;

import java.math.BigDecimal;

public record HypotheticalTradeToCreateControllerDto(
        String isin,
        BigDecimal positionSize,
        HypotheticalTrade.RiskMetricType riskMetric
) {
}
