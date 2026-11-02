package team.anonyms.stockcalculator.riskmetricservice.dto.service.scenario;

import java.util.UUID;

public record ScenarioToUpdateServiceDto(
        UUID ownerId,
        UUID scenarioId,
        String name
) {
}
