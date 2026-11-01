package team.anonyms.dv01.riskservice.mapper;

import org.mapstruct.Mapper;
import team.anonyms.dv01.riskservice.dto.controller.hypotheticaltrade.HypotheticalTradeControllerDto;
import team.anonyms.dv01.riskservice.dto.controller.hypotheticaltrade.HypotheticalTradeResultControllerDto;
import team.anonyms.dv01.riskservice.dto.controller.hypotheticaltrade.HypotheticalTradeToCreateControllerDto;
import team.anonyms.dv01.riskservice.dto.controller.hypotheticaltrade.HypotheticalTradeToUpdateControllerDto;
import team.anonyms.dv01.riskservice.dto.service.hypotheticaltrade.HypotheticalTradeResultServiceDto;
import team.anonyms.dv01.riskservice.dto.service.hypotheticaltrade.HypotheticalTradeServiceDto;
import team.anonyms.dv01.riskservice.dto.service.hypotheticaltrade.HypotheticalTradeToCreateServiceDto;
import team.anonyms.dv01.riskservice.dto.service.hypotheticaltrade.HypotheticalTradeToUpdateServiceDto;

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
