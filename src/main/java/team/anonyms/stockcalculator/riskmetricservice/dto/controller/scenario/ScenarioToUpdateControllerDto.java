package team.anonyms.stockcalculator.riskmetricservice.dto.controller.scenario;

import java.util.UUID;

public record ScenarioToUpdateControllerDto(
        UUID scenarioId,
        String name
) {
}
