package team.anonyms.stockcalculator.riskmetricservice.entity.riskmetric;

import io.smallrye.common.constraint.NotNull;
import jakarta.persistence.*;
import lombok.*;
import team.anonyms.stockcalculator.riskmetricservice.entity.RiskMetricCalculationResult;

import java.math.BigDecimal;
import java.util.UUID;

@Entity
@Getter
@Setter
@AllArgsConstructor
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@Builder
public class Dv01CalculationResult {
    @Setter(AccessLevel.NONE)
    @Id
    private UUID riskMetricCalculationResultId;

    @NotNull
    private BigDecimal fairValueInRubles;

    @NotNull
    private BigDecimal appliedConvexity;

    @NotNull
    private BigDecimal appliedModifiedDuration;

    @MapsId
    @OneToOne(optional = false)
    @JoinColumn(name = "risk_metric_calculation_result_id")
    private RiskMetricCalculationResult riskMetricCalculationResult;
}
