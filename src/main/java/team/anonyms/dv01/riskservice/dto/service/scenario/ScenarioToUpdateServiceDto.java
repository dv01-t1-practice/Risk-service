package team.anonyms.dv01.riskservice.dto.service.scenario;

import java.util.UUID;

public record ScenarioToUpdateServiceDto(
        UUID ownerId,
        UUID scenarioId,
        String name
) {
}
