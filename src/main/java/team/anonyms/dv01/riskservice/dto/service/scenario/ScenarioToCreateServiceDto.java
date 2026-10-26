package team.anonyms.dv01.riskservice.dto.service.scenario;

import team.anonyms.dv01.riskservice.dto.service.hypotheticaltrade.HypotheticalTradeToCreateServiceDto;

import java.util.List;
import java.util.UUID;

public record ScenarioToCreateServiceDto(
        UUID ownerId,
        String name,
        List<HypotheticalTradeToCreateServiceDto> hypotheticalTrades
) {
}
