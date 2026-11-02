package team.anonyms.stockcalculator.riskmetricservice.dto.controller.hypotheticaltrade;

import team.anonyms.stockcalculator.riskmetricservice.entity.RiskMetric;

import java.util.List;
import java.util.UUID;

public record HypotheticalTradeControllerDto(
        UUID id,
        String isin,
        Integer positionSize,
        List<RiskMetric.Type> type
) {
}
