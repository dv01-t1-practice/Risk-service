package team.anonyms.dv01.riskservice.controller;

import jakarta.ws.rs.*;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.jboss.resteasy.reactive.ResponseStatus;
import org.jboss.resteasy.reactive.RestQuery;
import team.anonyms.dv01.riskservice.dto.controller.hypotheticaltrade.HypotheticalTradeControllerDto;
import team.anonyms.dv01.riskservice.dto.controller.hypotheticaltrade.HypotheticalTradeResultControllerDto;
import team.anonyms.dv01.riskservice.dto.controller.hypotheticaltrade.HypotheticalTradeToCreateControllerDto;
import team.anonyms.dv01.riskservice.dto.controller.hypotheticaltrade.HypotheticalTradeToUpdateControllerDto;
import team.anonyms.dv01.riskservice.mapper.HypotheticalTradeMapper;
import team.anonyms.dv01.riskservice.service.HypotheticalTradeService;

import java.util.List;
import java.util.UUID;

@Slf4j
@RequiredArgsConstructor
@Path("/hypothetical-trade")
public class HypotheticalTradeController {
    private final HypotheticalTradeService hypotheticalTradeService;
    private final HypotheticalTradeMapper hypotheticalTradeMapper;

    @GET
    public List<HypotheticalTradeControllerDto> getAllHypotheticalTradesByScenarioId(
            @HeaderParam("X-User-Id") UUID userId,
            @RestQuery UUID scenarioId
    ) {
        log.atInfo()
                .setMessage("API endpoint is called")
                .addKeyValue("API endpoint", "GET /hypothetical-trade")
                .addKeyValue("userId", userId)
                .addKeyValue("scenarioId", scenarioId)
                .log();

        return hypotheticalTradeService.getAllHypotheticalTradesByScenarioId(userId, scenarioId)
                .stream().map(hypotheticalTradeMapper::hypotheticalTradeServiceToControllerDto).toList();
    }

    @GET
    @Path("/result")
    @ResponseStatus(200)
    public List<HypotheticalTradeResultControllerDto> getAllHypotheticalTradeResultsByScenarioId(
            @HeaderParam("X-User-Id") UUID userId,
            @RestQuery UUID scenarioId
    ) {
        log.atInfo()
                .setMessage("API endpoint is called")
                .addKeyValue("API endpoint", "GET /hypothetical-trade/result")
                .addKeyValue("userId", userId)
                .addKeyValue("scenarioId", scenarioId)
                .log();

        return hypotheticalTradeService.getAllHypotheticalTradeResultsByScenarioId(userId, scenarioId)
                .stream().map(hypotheticalTradeMapper::hypotheticalTradeResultServiceToControllerDto).toList();
    }

    @POST
    @ResponseStatus(201)
    public void createHypotheticalTrade(
            @HeaderParam("X-User-Id") UUID userId,
            @RestQuery("scenarioId") UUID scenarioId,
            HypotheticalTradeToCreateControllerDto dto
    ) {
        log.atInfo()
                .setMessage("API endpoint is called")
                .addKeyValue("API endpoint", "POST /hypothetical-trade?scenarioId=")
                .addKeyValue("userId", userId)
                .addKeyValue("scenarioId", scenarioId)
                .addKeyValue("hypotheticalTradeToCreate", dto)
                .log();

        hypotheticalTradeService.createHypotheticalTrade(
                userId,
                scenarioId,
                hypotheticalTradeMapper.hypotheticalTradeToCreateControllerToServiceDto(dto)
        );
    }

    @PUT
    @ResponseStatus(200)
    public void updateHypotheticalTrade(
            @HeaderParam("X-User-Id") UUID userId,
            HypotheticalTradeToUpdateControllerDto dto
    ) {
        log.atInfo()
                .setMessage("API endpoint is called")
                .addKeyValue("API endpoint", "PUT /hypothetical-trade")
                .addKeyValue("userId", userId)
                .addKeyValue("hypotheticalTradeToUpdate", dto)
                .log();

        hypotheticalTradeService.updateHypotheticalTrade(
                hypotheticalTradeMapper.hypotheticalTradeToUpdateControllerToServiceDto(userId, dto)
        );
    }

    @DELETE
    @ResponseStatus(204)
    public void deleteHypotheticalTrade(@HeaderParam("X-User-Id") UUID userId, @RestQuery UUID hypotheticalTradeId) {
        log.atInfo()
                .setMessage("API endpoint is called")
                .addKeyValue("API endpoint", "DELETE /hypothetical-trade")
                .addKeyValue("userId", userId)
                .addKeyValue("hypotheticalTradeId", hypotheticalTradeId)
                .log();

        hypotheticalTradeService.deleteHypotheticalTrade(userId, hypotheticalTradeId);
    }
}
