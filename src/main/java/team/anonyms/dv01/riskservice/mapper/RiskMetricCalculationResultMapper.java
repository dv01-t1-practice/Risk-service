package team.anonyms.dv01.riskservice.mapper;

import org.mapstruct.Mapper;
import team.anonyms.dv01.riskservice.dto.controller.calculatedriskmetric.RiskMetricCalculationResultControllerDto;
import team.anonyms.dv01.riskservice.dto.service.calculatedriskmetric.RiskMetricCalculationResultServiceDto;

@Mapper
public interface RiskMetricCalculationResultMapper {
    RiskMetricCalculationResultControllerDto calculatedRiskMetricServiceToControllerDto(
            RiskMetricCalculationResultServiceDto riskMetricCalculationResultServiceDto
    );
}
