package team.anonyms.stockcalculator.riskmetricservice.dto.service.hypotheticaltrade;

import team.anonyms.stockcalculator.riskmetricservice.entity.RiskMetric;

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
