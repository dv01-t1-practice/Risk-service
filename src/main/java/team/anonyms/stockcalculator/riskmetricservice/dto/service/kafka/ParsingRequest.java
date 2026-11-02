package team.anonyms.stockcalculator.riskmetricservice.dto.service.kafka;

import io.quarkus.runtime.annotations.RegisterForReflection;
import team.anonyms.stockcalculator.riskmetricservice.entity.RiskMetric;

import java.util.List;
import java.util.UUID;

@RegisterForReflection
public record ParsingRequest(
        UUID scenarioId,
        String isin,
        List<RiskMetric.Type> riskMetrics
) {
}
