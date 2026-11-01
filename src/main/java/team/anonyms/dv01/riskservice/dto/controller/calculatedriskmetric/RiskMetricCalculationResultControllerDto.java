package team.anonyms.dv01.riskservice.dto.controller.calculatedriskmetric;

import team.anonyms.dv01.riskservice.dto.service.calculatedriskmetric.RiskMetricResultDetails;
import team.anonyms.dv01.riskservice.entity.RiskMetric;

import java.math.BigDecimal;

public record RiskMetricCalculationResultControllerDto(
        RiskMetric.Type type,
        BigDecimal calculatedRiskMetric,
        RiskMetricResultDetails riskMetricResultDetails
) {
}