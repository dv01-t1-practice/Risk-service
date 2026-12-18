package team.anonyms.stockcalculator.riskmetricservice.dto.service.kafka;

import com.fasterxml.jackson.databind.JsonNode;
import io.quarkus.runtime.annotations.RegisterForReflection;

import java.time.Instant;
import java.util.UUID;

/**
 * Answer of the parsing service to a {@link ParsingRequest}
 *
 * @param errorMessage {@code null} if {@code status} is SUCCESS
 * @param instrumentSnapshot {@code null} if {@code status} is FAILED
 */
@RegisterForReflection
public record ParsingResult(
        UUID scenarioId,
        UUID hypotheticalTradeId,
        String isin,
        Status status,
        String errorMessage,
        InstrumentSnapshot instrumentSnapshot
) {
    public enum Status {
        SUCCESS,
        FAILED
    }

    /**
     * Pure market data of an instrument; the same as {@code GET /snapshot/{id}} of the parsing service returns
     *
     * @param instrumentDetails type-specific data, e.g.
     *                          {@link team.anonyms.stockcalculator.riskmetricservice.dto.service.instrumentdetails.BondDetails}
     *                          for {@code BOND}
     */
    @RegisterForReflection
    public record InstrumentSnapshot(
            UUID id,
            String instrumentType,
            String isin,
            String secId,
            String boardId,
            String shortName,
            String name,
            String source,
            Instant fetchedAt,
            JsonNode instrumentDetails
    ) {
    }
}
