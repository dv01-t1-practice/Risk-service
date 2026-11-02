package team.anonyms.stockcalculator.riskmetricservice.mapper;

import org.mapstruct.Mapper;
import team.anonyms.stockcalculator.riskmetricservice.dto.controller.hypotheticaltrade.*;
import team.anonyms.stockcalculator.riskmetricservice.dto.service.hypotheticaltrade.*;

import java.util.UUID;

@Mapper(uses = RiskMetricCalculationResultMapper.class)
public interface HypotheticalTradeMapper {
    HypotheticalTradeToCreateServiceDto hypotheticalTradeToCreateControllerToServiceDto(
            HypotheticalTradeToCreateControllerDto hypotheticalTradeToCreateControllerDto
    );

    HypotheticalTradeToUpdateServiceDto hypotheticalTradeToUpdateControllerToServiceDto(
            UUID ownerId,
            HypotheticalTradeToUpdateControllerDto hypotheticalTradeToUpdateControllerDto
    );

    HypotheticalTradeControllerDto hypotheticalTradeServiceToControllerDto(
            HypotheticalTradeServiceDto hypotheticalTradeServiceDto
    );

    HypotheticalTradeResultControllerDto hypotheticalTradeResultServiceToControllerDto(
            HypotheticalTradeResultServiceDto hypotheticalTradeResultServiceDto
    );
}
