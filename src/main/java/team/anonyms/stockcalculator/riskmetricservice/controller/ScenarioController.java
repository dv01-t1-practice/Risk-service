package team.anonyms.stockcalculator.riskmetricservice.controller;

import jakarta.ws.rs.*;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.jboss.resteasy.reactive.ResponseStatus;
import org.jboss.resteasy.reactive.RestQuery;
import team.anonyms.stockcalculator.riskmetricservice.dto.controller.scenario.ScenarioControllerDto;
import team.anonyms.stockcalculator.riskmetricservice.dto.controller.scenario.ScenarioToCreateControllerDto;
import team.anonyms.stockcalculator.riskmetricservice.dto.controller.scenario.ScenarioToUpdateControllerDto;
import team.anonyms.stockcalculator.riskmetricservice.mapper.ScenarioMapper;
import team.anonyms.stockcalculator.riskmetricservice.service.ScenarioService;
import team.anonyms.stockcalculator.riskmetricservice.validation.InputValidator;

import java.util.List;
import java.util.UUID;

@Slf4j
@RequiredArgsConstructor
@Path("/scenario")
public class ScenarioController {
    private final ScenarioService scenarioService;
    private final ScenarioMapper scenarioMapper;

    @GET
    @ResponseStatus(200)
    public List<ScenarioControllerDto> getPaginatedScenarios(
            @HeaderParam("X-User-Id") UUID userId,
            @RestQuery @DefaultValue("0") int page,
            @RestQuery @DefaultValue("5") int size
    ) {
        log.atInfo()
                .setMessage("API endpoint is called")
                .addKeyValue("API endpoint", "GET /scenario?page=,size=")
                .addKeyValue("userId", userId)
                .addKeyValue("page", page)
                .addKeyValue("size", size)
                .log();

        return scenarioService.getPaginatedScenarios(userId, InputValidator.pagination(page, size))
                .stream().map(scenarioMapper::scenarioServiceToControllerDto).toList();
    }

    @POST
    @ResponseStatus(201)
    public void createScenario(@HeaderParam("X-User-Id") UUID userId, ScenarioToCreateControllerDto dto) {
        log.atInfo()
                .setMessage("API endpoint is called")
                .addKeyValue("API endpoint", "POST /scenario")
                .addKeyValue("userId", userId)
                .addKeyValue("scenarioToCreate", dto)
                .log();

        scenarioService.createScenario(
                scenarioMapper.scenarioToCreateControllerToServiceDto(userId, InputValidator.scenarioToCreate(dto))
        );
    }

    @PUT
    @ResponseStatus(200)
    public void updateScenarios(@HeaderParam("X-User-Id") UUID userId, ScenarioToUpdateControllerDto dto) {
        log.atInfo()
                .setMessage("API endpoint is called")
                .addKeyValue("API endpoint", "PUT /scenario")
                .addKeyValue("userId", userId)
                .addKeyValue("scenarioToUpdate", dto)
                .log();

        scenarioService.updateScenario(
                scenarioMapper.scenarioToUpdateControllerToServiceDto(userId, InputValidator.scenarioToUpdate(dto))
        );
    }

    @DELETE
    @ResponseStatus(204)
    public void deleteScenario(@HeaderParam("X-User-Id") UUID userId, @RestQuery UUID scenarioId) {
        log.atInfo()
                .setMessage("API endpoint is called")
                .addKeyValue("API endpoint", "DELETE /scenario")
                .addKeyValue("userId", userId)
                .addKeyValue("scenarioId", scenarioId)
                .log();

        scenarioService.deleteScenario(userId, InputValidator.requireQueryId(scenarioId, "scenarioId"));
    }
}
