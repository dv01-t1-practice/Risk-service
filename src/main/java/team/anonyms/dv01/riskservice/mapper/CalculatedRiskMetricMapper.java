package team.anonyms.dv01.riskservice.mapper;

import org.mapstruct.Mapper;
import team.anonyms.dv01.riskservice.dto.controller.calculatedriskmetric.CalculatedRiskMetricControllerDto;
import team.anonyms.dv01.riskservice.dto.service.calculatedriskmetric.CalculatedRiskMetricServiceDto;

@Mapper
public interface CalculatedRiskMetricMapper {
    CalculatedRiskMetricControllerDto calculatedRiskMetricServiceToControllerDto(
            CalculatedRiskMetricServiceDto calculatedRiskMetricServiceDto
    );
}
