package team.anonyms.stockcalculator.riskmetricservice.entity;

import io.smallrye.common.constraint.NotNull;
import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.UpdateTimestamp;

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

    @UpdateTimestamp
    @NotNull
    private Instant calculatedAt;

    @MapsId
    @OneToOne(optional = false)
    private RiskMetric riskMetric;
}
