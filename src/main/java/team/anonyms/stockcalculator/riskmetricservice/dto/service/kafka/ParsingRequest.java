package team.anonyms.stockcalculator.riskmetricservice.dto.service.kafka;

import io.quarkus.runtime.annotations.RegisterForReflection;

import java.util.UUID;

/**
 * Request to the parsing service to take a snapshot of an instrument.
 * {@code scenarioId} and {@code hypotheticalTradeId} are returned back in {@link ParsingResult}.
 */
@RegisterForReflection
public record ParsingRequest(
        UUID scenarioId,
        UUID hypotheticalTradeId,
        String isin
) {
}
