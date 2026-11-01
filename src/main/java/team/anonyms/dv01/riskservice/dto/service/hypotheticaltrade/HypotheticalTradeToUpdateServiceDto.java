package team.anonyms.dv01.riskservice.dto.service.hypotheticaltrade;

import team.anonyms.dv01.riskservice.entity.RiskMetric;

import java.util.List;
import java.util.UUID;

public record HypotheticalTradeToUpdateServiceDto(
        UUID ownerId,
        UUID hypotheticalTradeId,
        String isin,
        Integer positionSize,
        List<RiskMetric.Type> riskMetrics
) {
}
