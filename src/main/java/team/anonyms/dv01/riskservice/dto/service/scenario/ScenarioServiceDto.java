package team.anonyms.dv01.riskservice.dto.service.scenario;

import team.anonyms.dv01.riskservice.entity.Scenario;

import java.time.Instant;
import java.util.UUID;

public record ScenarioServiceDto(
        UUID id,
        String name,
        Scenario.ScenarioStatus status,
        Instant updatedAt
) {
}
