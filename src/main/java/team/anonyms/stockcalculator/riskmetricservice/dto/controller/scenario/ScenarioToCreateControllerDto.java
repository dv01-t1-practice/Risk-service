package team.anonyms.stockcalculator.riskmetricservice.dto.controller.scenario;

import team.anonyms.stockcalculator.riskmetricservice.dto.controller.hypotheticaltrade.HypotheticalTradeToCreateControllerDto;

import java.util.List;

public record ScenarioToCreateControllerDto(
        String name,
        List<HypotheticalTradeToCreateControllerDto> hypotheticalTrades
) {
}
