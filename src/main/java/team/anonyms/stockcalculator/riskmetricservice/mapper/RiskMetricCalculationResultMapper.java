package team.anonyms.stockcalculator.riskmetricservice.mapper;

import org.mapstruct.Mapper;
import team.anonyms.stockcalculator.riskmetricservice.dto.controller.calculatedriskmetric.RiskMetricCalculationResultControllerDto;
import team.anonyms.stockcalculator.riskmetricservice.dto.service.calculatedriskmetric.RiskMetricCalculationResultServiceDto;

@Mapper
public interface RiskMetricCalculationResultMapper {
    RiskMetricCalculationResultControllerDto calculatedRiskMetricServiceToControllerDto(
            RiskMetricCalculationResultServiceDto riskMetricCalculationResultServiceDto
    );
}
