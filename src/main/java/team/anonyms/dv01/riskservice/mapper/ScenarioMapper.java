package team.anonyms.dv01.riskservice.mapper;

import org.mapstruct.Mapper;
import team.anonyms.dv01.riskservice.dto.controller.scenario.ScenarioControllerDto;
import team.anonyms.dv01.riskservice.dto.controller.scenario.ScenarioToCreateControllerDto;
import team.anonyms.dv01.riskservice.dto.controller.scenario.ScenarioToUpdateControllerDto;
import team.anonyms.dv01.riskservice.dto.service.scenario.ScenarioServiceDto;
import team.anonyms.dv01.riskservice.dto.service.scenario.ScenarioToCreateServiceDto;
import team.anonyms.dv01.riskservice.dto.service.scenario.ScenarioToUpdateServiceDto;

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
}