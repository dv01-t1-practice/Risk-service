package team.anonyms.stockcalculator.riskmetricservice.dto.service.scenario;

import team.anonyms.stockcalculator.riskmetricservice.entity.Scenario;

import java.time.Instant;
import java.util.UUID;

public record ScenarioServiceDto(
        UUID id,
        String name,
        Scenario.ScenarioStatus status,
        Instant updatedAt
) {
}
