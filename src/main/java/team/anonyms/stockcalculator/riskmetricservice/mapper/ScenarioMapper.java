package team.anonyms.stockcalculator.riskmetricservice.mapper;

import org.mapstruct.Mapper;
import team.anonyms.stockcalculator.riskmetricservice.dto.controller.scenario.ScenarioControllerDto;
import team.anonyms.stockcalculator.riskmetricservice.dto.controller.scenario.ScenarioResultControllerDto;
import team.anonyms.stockcalculator.riskmetricservice.dto.controller.scenario.ScenarioToCreateControllerDto;
import team.anonyms.stockcalculator.riskmetricservice.dto.controller.scenario.ScenarioToUpdateControllerDto;
import team.anonyms.stockcalculator.riskmetricservice.dto.service.scenario.ScenarioResultServiceDto;
import team.anonyms.stockcalculator.riskmetricservice.dto.service.scenario.ScenarioServiceDto;
import team.anonyms.stockcalculator.riskmetricservice.dto.service.scenario.ScenarioToCreateServiceDto;
import team.anonyms.stockcalculator.riskmetricservice.dto.service.scenario.ScenarioToUpdateServiceDto;

import java.util.UUID;

@Mapper(uses = HypotheticalTradeMapper.class)
public interface ScenarioMapper {
    ScenarioToCreateServiceDto scenarioToCreateControllerToServiceDto(
            UUID ownerId,
            ScenarioToCreateControllerDto scenarioToCreateControllerDto
    );

    ScenarioToUpdateServiceDto scenarioToUpdateControllerToServiceDto(
            UUID ownerId,
            ScenarioToUpdateControllerDto scenarioToUpdateControllerDto
    );

    ScenarioControllerDto scenarioServiceToControllerDto(ScenarioServiceDto scenarioServiceDto);

    ScenarioResultControllerDto scenarioResultServiceToControllerDto(ScenarioResultServiceDto scenarioResultServiceDto);
}