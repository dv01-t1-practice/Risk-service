package team.anonyms.dv01.riskservice.dto.controller.hypotheticaltrade;

import team.anonyms.dv01.riskservice.entity.HypotheticalTrade;

import java.math.BigDecimal;
import java.util.UUID;

public record HypotheticalTradeToUpdateControllerDto(
        UUID hypotheticalTradeId,
        String isin,
        BigDecimal positionSize,
        HypotheticalTrade.RiskMetricType riskMetric
) {
}
