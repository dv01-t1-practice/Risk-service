package team.anonyms.stockcalculator.riskmetricservice.entity;

import io.smallrye.common.constraint.NotNull;
import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.time.Instant;
import java.util.UUID;

@Entity
@Getter
@AllArgsConstructor
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@Builder
public class HypotheticalTrade {
    public enum CalculationStatus {
        /**
         * Risk metrics have not been calculated since the trade was created or changed
         */
        CREATED,
        /**
         * A snapshot of the instrument is requested from the parsing service
         */
        PARSING,
        CALCULATED,
        /**
         * The instrument cannot be parsed or its risk metrics cannot be calculated; see {@code calculationError}
         */
        FAILED
    }

    private static final int MAX_CALCULATION_ERROR_LENGTH = 1000;

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @ManyToOne(optional = false)
    @NotNull
    private Scenario scenario;

    @Setter
    @NotNull
    private String isin;

    @Setter
    @NotNull
    private Integer positionSize;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.NAMED_ENUM)
    @NotNull
    @Builder.Default
    private CalculationStatus calculationStatus = CalculationStatus.CREATED;

    private String calculationError;

    private Instant parsingRequestedAt;

    public void markCreated() {
        calculationStatus = CalculationStatus.CREATED;
        calculationError = null;
    }

    public void markParsingRequested(Instant requestedAt) {
        calculationStatus = CalculationStatus.PARSING;
        calculationError = null;
        parsingRequestedAt = requestedAt;
    }

    public void markCalculated() {
        calculationStatus = CalculationStatus.CALCULATED;
        calculationError = null;
    }

    public void markFailed(String error) {
        calculationStatus = CalculationStatus.FAILED;
        calculationError = error == null || error.length() <= MAX_CALCULATION_ERROR_LENGTH
                ? error
                : error.substring(0, MAX_CALCULATION_ERROR_LENGTH);
    }
}
