package team.anonyms.stockcalculator.riskmetricservice.dto.service.scenario;

import team.anonyms.stockcalculator.riskmetricservice.dto.service.hypotheticaltrade.HypotheticalTradeToCreateServiceDto;

import java.util.List;
import java.util.UUID;

public record ScenarioToCreateServiceDto(
        UUID ownerId,
        String name,
        List<HypotheticalTradeToCreateServiceDto> hypotheticalTrades
) {
}
