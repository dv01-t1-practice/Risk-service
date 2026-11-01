package team.anonyms.dv01.riskservice.entity.details;

import io.smallrye.common.constraint.NotNull;
import jakarta.persistence.*;
import lombok.*;
import team.anonyms.dv01.riskservice.entity.RiskMetricCalculationResult;

import java.math.BigDecimal;
import java.util.UUID;

@Entity
@Getter
@Setter
@AllArgsConstructor
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@Builder
@Table(name = "dv01_calculation_result_details")
public class Dv01CalculationResultDetail {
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
    @JoinColumn(name = "risk")
    private RiskMetricCalculationResult riskMetricCalculationResult;
}
