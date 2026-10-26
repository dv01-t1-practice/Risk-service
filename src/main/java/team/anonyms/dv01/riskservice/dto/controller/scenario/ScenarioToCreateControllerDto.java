package team.anonyms.dv01.riskservice.dto.controller.scenario;

import team.anonyms.dv01.riskservice.dto.controller.hypotheticaltrade.HypotheticalTradeToCreateControllerDto;

import java.util.List;

public record ScenarioToCreateControllerDto(
        String name,
        List<HypotheticalTradeToCreateControllerDto> hypotheticalTrades
) {
}
