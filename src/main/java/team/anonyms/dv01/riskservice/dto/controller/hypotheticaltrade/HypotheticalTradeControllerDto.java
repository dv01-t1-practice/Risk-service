package team.anonyms.dv01.riskservice.dto.controller.hypotheticaltrade;

import team.anonyms.dv01.riskservice.entity.RiskMetric;

import java.util.List;
import java.util.UUID;

public record HypotheticalTradeControllerDto(
        UUID id,
        String isin,
        Integer positionSize,
        List<RiskMetric.Type> type
) {
}
