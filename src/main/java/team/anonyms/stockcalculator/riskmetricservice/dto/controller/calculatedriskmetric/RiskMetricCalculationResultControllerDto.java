package team.anonyms.stockcalculator.riskmetricservice.dto.controller.calculatedriskmetric;

import team.anonyms.stockcalculator.riskmetricservice.dto.service.calculatedriskmetric.RiskMetricResultDetails;
import team.anonyms.stockcalculator.riskmetricservice.entity.RiskMetric;

import java.math.BigDecimal;

public record RiskMetricCalculationResultControllerDto(
        RiskMetric.Type type,
        BigDecimal calculatedRiskMetric,
        RiskMetricResultDetails riskMetricResultDetails
) {
}