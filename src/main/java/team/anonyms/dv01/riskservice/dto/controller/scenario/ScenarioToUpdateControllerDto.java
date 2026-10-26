package team.anonyms.dv01.riskservice.dto.controller.scenario;

import java.util.UUID;

public record ScenarioToUpdateControllerDto(
        UUID scenarioId,
        String name
) {
}
