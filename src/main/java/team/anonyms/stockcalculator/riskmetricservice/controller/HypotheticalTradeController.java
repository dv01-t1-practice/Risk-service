package team.anonyms.stockcalculator.riskmetricservice.controller;

import jakarta.ws.rs.*;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.jboss.resteasy.reactive.ResponseStatus;
import org.jboss.resteasy.reactive.RestQuery;
import team.anonyms.stockcalculator.riskmetricservice.dto.controller.hypotheticaltrade.HypotheticalTradeControllerDto;
import team.anonyms.stockcalculator.riskmetricservice.dto.controller.hypotheticaltrade.HypotheticalTradeToCreateControllerDto;
import team.anonyms.stockcalculator.riskmetricservice.dto.controller.hypotheticaltrade.HypotheticalTradeToUpdateControllerDto;
import team.anonyms.stockcalculator.riskmetricservice.mapper.HypotheticalTradeMapper;
import team.anonyms.stockcalculator.riskmetricservice.service.HypotheticalTradeService;
import team.anonyms.stockcalculator.riskmetricservice.validation.InputValidator;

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

        return hypotheticalTradeService.getAllHypotheticalTradesByScenarioId(
                        userId,
                        InputValidator.requireQueryId(scenarioId, "scenarioId")
                )
                .stream().map(hypotheticalTradeMapper::hypotheticalTradeServiceToControllerDto).toList();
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
                InputValidator.requireQueryId(scenarioId, "scenarioId"),
                hypotheticalTradeMapper.hypotheticalTradeToCreateControllerToServiceDto(InputValidator.tradeToCreate(dto))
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
                hypotheticalTradeMapper.hypotheticalTradeToUpdateControllerToServiceDto(
                        userId,
                        InputValidator.tradeToUpdate(dto)
                )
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

        hypotheticalTradeService.deleteHypotheticalTrade(
                userId,
                InputValidator.requireQueryId(hypotheticalTradeId, "hypotheticalTradeId")
        );
    }
}
