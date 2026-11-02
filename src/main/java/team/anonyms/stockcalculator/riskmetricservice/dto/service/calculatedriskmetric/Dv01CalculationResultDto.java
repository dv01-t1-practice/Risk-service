package team.anonyms.stockcalculator.riskmetricservice.dto.service.calculatedriskmetric;

import lombok.AllArgsConstructor;
import lombok.Getter;

import java.math.BigDecimal;

@Getter
@AllArgsConstructor
public class Dv01CalculationResultDto extends RiskMetricResultDetails {
    private final BigDecimal fairValueInRubles;
    private final BigDecimal appliedConvexity;
    private final BigDecimal appliedModifiedDuration;
}
