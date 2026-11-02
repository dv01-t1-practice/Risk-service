package team.anonyms.stockcalculator.riskmetricservice.mapper;

import org.mapstruct.Mapper;
import team.anonyms.stockcalculator.riskmetricservice.dto.controller.riskmetric.RiskMetricControllerDto;
import team.anonyms.stockcalculator.riskmetricservice.dto.service.riskmetric.RiskMetricServiceDto;

import java.util.List;

@Mapper
public interface RiskMetricMapper {
    RiskMetricControllerDto rickMetricServiceToControllerDto(RiskMetricServiceDto riskMetricServiceDto);

    default List<RiskMetricControllerDto> riskMetricListServiceToControllerDto(
            List<RiskMetricServiceDto> riskMetricServiceDtos
    ) {
        return riskMetricServiceDtos.stream().map(this::rickMetricServiceToControllerDto).toList();
    }
}
