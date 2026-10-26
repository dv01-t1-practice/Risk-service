package team.anonyms.dv01.riskservice.entity;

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
@Table(name = "calculated_risk_metrics")
public class CalculatedRiskMetric {
    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @OneToOne(optional = false)
    @NotNull
    private HypotheticalTrade hypotheticalTrade;

    @NotNull
    private UUID instrumentSnapshotId;

    @NotNull
    private BigDecimal currentFairValueRubles;

    @NotNull
    private BigDecimal fixRateToRubles;

    @NotNull
    private Instant fixRateAsOf;

    @NotNull
    private BigDecimal appliedConvexity;

    @NotNull
    private String resultCurrency;

    @NotNull
    private BigDecimal calculatedRiskMetric;
}
