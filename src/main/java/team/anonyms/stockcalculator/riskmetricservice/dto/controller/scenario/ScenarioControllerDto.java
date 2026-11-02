package team.anonyms.stockcalculator.riskmetricservice.dto.controller.scenario;

import team.anonyms.stockcalculator.riskmetricservice.entity.Scenario;

import java.time.Instant;
import java.util.UUID;

public record ScenarioControllerDto(
        UUID id,
        String name,
        Scenario.ScenarioStatus status,
        Instant updatedAt
) {
}
