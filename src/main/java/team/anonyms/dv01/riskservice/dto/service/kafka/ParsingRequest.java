package team.anonyms.dv01.riskservice.dto.service.kafka;

import java.util.UUID;

public record ParsingRequest(
        UUID scenarioId,
        String riskMetric,
        String isin
) {
}
