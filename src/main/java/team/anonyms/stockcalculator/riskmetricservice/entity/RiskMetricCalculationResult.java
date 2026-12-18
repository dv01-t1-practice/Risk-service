package team.anonyms.stockcalculator.riskmetricservice.entity;

import io.smallrye.common.constraint.NotNull;
import jakarta.persistence.*;
import lombok.*;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

@Entity
@Getter
@Setter
@AllArgsConstructor
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@Builder
public class RiskMetricCalculationResult {
    @Setter(AccessLevel.NONE)
    @Id
    private UUID riskMetricId;

    @NotNull
    private UUID instrumentSnapshotId;

    @NotNull
    private BigDecimal calculatedRiskMetric;

    /**
     * Set on every calculation, even if the result is the same: e.g. a snapshot from Redis is reused
     */
    @NotNull
    private Instant calculatedAt;

    @MapsId
    @OneToOne(optional = false)
    private RiskMetric riskMetric;
}
