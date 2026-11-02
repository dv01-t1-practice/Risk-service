package team.anonyms.stockcalculator.riskmetricservice.mapper;

import org.mapstruct.Mapper;
import team.anonyms.stockcalculator.riskmetricservice.dto.controller.hypotheticaltrade.HypotheticalTradeControllerDto;
import team.anonyms.stockcalculator.riskmetricservice.dto.controller.hypotheticaltrade.HypotheticalTradeResultControllerDto;
import team.anonyms.stockcalculator.riskmetricservice.dto.controller.hypotheticaltrade.HypotheticalTradeToCreateControllerDto;
import team.anonyms.stockcalculator.riskmetricservice.dto.controller.hypotheticaltrade.HypotheticalTradeToUpdateControllerDto;
import team.anonyms.stockcalculator.riskmetricservice.dto.service.hypotheticaltrade.HypotheticalTradeResultServiceDto;
import team.anonyms.stockcalculator.riskmetricservice.dto.service.hypotheticaltrade.HypotheticalTradeServiceDto;
import team.anonyms.stockcalculator.riskmetricservice.dto.service.hypotheticaltrade.HypotheticalTradeToCreateServiceDto;
import team.anonyms.stockcalculator.riskmetricservice.dto.service.hypotheticaltrade.HypotheticalTradeToUpdateServiceDto;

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
