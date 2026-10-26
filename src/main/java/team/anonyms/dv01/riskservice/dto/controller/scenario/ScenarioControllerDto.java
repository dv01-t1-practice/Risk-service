package team.anonyms.dv01.riskservice.dto.controller.scenario;

import team.anonyms.dv01.riskservice.entity.Scenario;

import java.time.Instant;
import java.util.UUID;

public record ScenarioControllerDto(
        UUID id,
        String name,
        Scenario.ScenarioStatus status,
        Instant updatedAt
) {
}
