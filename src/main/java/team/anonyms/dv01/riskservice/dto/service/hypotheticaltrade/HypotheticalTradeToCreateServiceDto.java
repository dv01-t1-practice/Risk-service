package team.anonyms.dv01.riskservice.dto.service.hypotheticaltrade;

import team.anonyms.dv01.riskservice.entity.RiskMetric;

import java.util.List;

public record HypotheticalTradeToCreateServiceDto(
        String isin,
        Integer positionSize,
        List<RiskMetric.Type> riskMetrics
) {
}
