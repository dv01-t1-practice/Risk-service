package team.anonyms.dv01.riskservice.dto.controller.hypotheticaltrade;

import team.anonyms.dv01.riskservice.entity.RiskMetric;

import java.util.List;

public record HypotheticalTradeToCreateControllerDto(
        String isin,
        Integer positionSize,
        List<RiskMetric.Type> riskMetrics
) {
}
