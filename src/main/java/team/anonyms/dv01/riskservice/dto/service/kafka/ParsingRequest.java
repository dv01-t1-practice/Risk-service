package team.anonyms.dv01.riskservice.dto.service.kafka;

import io.quarkus.runtime.annotations.RegisterForReflection;
import team.anonyms.dv01.riskservice.entity.RiskMetric;

import java.util.List;
import java.util.UUID;

@RegisterForReflection
public record ParsingRequest(
        UUID scenarioId,
        String isin,
        List<RiskMetric.Type> riskMetrics
) {
}
