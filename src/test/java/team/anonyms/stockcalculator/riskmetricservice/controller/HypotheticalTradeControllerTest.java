package team.anonyms.stockcalculator.riskmetricservice.controller;

import io.quarkus.test.InjectMock;
import io.quarkus.test.component.QuarkusComponentTest;
import jakarta.inject.Inject;
import jakarta.persistence.EntityNotFoundException;
import org.junit.jupiter.api.Test;
import team.anonyms.stockcalculator.riskmetricservice.dto.controller.hypotheticaltrade.HypotheticalTradeControllerDto;
import team.anonyms.stockcalculator.riskmetricservice.dto.controller.hypotheticaltrade.HypotheticalTradeToCreateControllerDto;
import team.anonyms.stockcalculator.riskmetricservice.dto.controller.hypotheticaltrade.HypotheticalTradeToUpdateControllerDto;
import team.anonyms.stockcalculator.riskmetricservice.dto.service.hypotheticaltrade.HypotheticalTradeServiceDto;
import team.anonyms.stockcalculator.riskmetricservice.dto.service.hypotheticaltrade.HypotheticalTradeToCreateServiceDto;
import team.anonyms.stockcalculator.riskmetricservice.dto.service.hypotheticaltrade.HypotheticalTradeToUpdateServiceDto;
import team.anonyms.stockcalculator.riskmetricservice.entity.HypotheticalTrade;
import team.anonyms.stockcalculator.riskmetricservice.entity.RiskMetric;
import team.anonyms.stockcalculator.riskmetricservice.exception.IdorException;
import team.anonyms.stockcalculator.riskmetricservice.exception.InvalidInputException;
import team.anonyms.stockcalculator.riskmetricservice.mapper.HypotheticalTradeMapper;
import team.anonyms.stockcalculator.riskmetricservice.service.HypotheticalTradeService;

import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@QuarkusComponentTest
class HypotheticalTradeControllerTest {
    @InjectMock
    HypotheticalTradeService hypotheticalTradeService;

    @InjectMock
    HypotheticalTradeMapper hypotheticalTradeMapper;

    @Inject
    HypotheticalTradeController controller;

    @Test
    void returnsScenarioTradesInServiceOrder() {
        UUID userId = UUID.randomUUID();
        UUID scenarioId = UUID.randomUUID();
        HypotheticalTradeServiceDto first = new HypotheticalTradeServiceDto(
                UUID.randomUUID(), "RU000A1038V6", 3, List.of(RiskMetric.Type.DV01),
                HypotheticalTrade.CalculationStatus.CALCULATED, null);
        HypotheticalTradeServiceDto second = new HypotheticalTradeServiceDto(
                UUID.randomUUID(), "SU26238RMFS4", 5, List.of(),
                HypotheticalTrade.CalculationStatus.FAILED, "Instrument is not found on MOEX");
        HypotheticalTradeControllerDto firstDto = new HypotheticalTradeControllerDto(
                first.id(), first.isin(), first.positionSize(), first.type(),
                first.calculationStatus(), first.calculationError());
        HypotheticalTradeControllerDto secondDto = new HypotheticalTradeControllerDto(
                second.id(), second.isin(), second.positionSize(), second.type(),
                second.calculationStatus(), second.calculationError());
        when(hypotheticalTradeService.getAllHypotheticalTradesByScenarioId(userId, scenarioId))
                .thenReturn(List.of(first, second));
        when(hypotheticalTradeMapper.hypotheticalTradeServiceToControllerDto(first)).thenReturn(firstDto);
        when(hypotheticalTradeMapper.hypotheticalTradeServiceToControllerDto(second)).thenReturn(secondDto);

        assertEquals(List.of(firstDto, secondDto),
                controller.getAllHypotheticalTradesByScenarioId(userId, scenarioId));
    }

    @Test
    void returnsEmptyScenarioWithoutMapping() {
        UUID userId = UUID.randomUUID();
        UUID scenarioId = UUID.randomUUID();
        when(hypotheticalTradeService.getAllHypotheticalTradesByScenarioId(userId, scenarioId))
                .thenReturn(List.of());

        assertEquals(List.of(), controller.getAllHypotheticalTradesByScenarioId(userId, scenarioId));
        verifyNoInteractions(hypotheticalTradeMapper);
    }

    @Test
    void rejectsListingWithoutScenarioId() {
        assertThrows(InvalidInputException.class,
                () -> controller.getAllHypotheticalTradesByScenarioId(UUID.randomUUID(), null));

        verifyNoInteractions(hypotheticalTradeService, hypotheticalTradeMapper);
    }

    @Test
    void createsTradeUsingMappedBody() {
        UUID userId = UUID.randomUUID();
        UUID scenarioId = UUID.randomUUID();
        HypotheticalTradeToCreateControllerDto request =
                new HypotheticalTradeToCreateControllerDto("RU000A1038V6", 3, List.of(RiskMetric.Type.DV01));
        HypotheticalTradeToCreateServiceDto mapped =
                new HypotheticalTradeToCreateServiceDto("RU000A1038V6", 3, List.of(RiskMetric.Type.DV01));
        when(hypotheticalTradeMapper.hypotheticalTradeToCreateControllerToServiceDto(request)).thenReturn(mapped);

        controller.createHypotheticalTrade(userId, scenarioId, request);

        verify(hypotheticalTradeService).createHypotheticalTrade(userId, scenarioId, mapped);
    }

    @Test
    void normalizesBodyBeforeMapping() {
        UUID userId = UUID.randomUUID();
        UUID scenarioId = UUID.randomUUID();
        HypotheticalTradeToCreateControllerDto request = new HypotheticalTradeToCreateControllerDto(
                " ru000a1038v6 ", 3, List.of(RiskMetric.Type.DV01, RiskMetric.Type.DV01));

        controller.createHypotheticalTrade(userId, scenarioId, request);

        verify(hypotheticalTradeMapper).hypotheticalTradeToCreateControllerToServiceDto(
                new HypotheticalTradeToCreateControllerDto("RU000A1038V6", 3, List.of(RiskMetric.Type.DV01)));
    }

    @Test
    void rejectsIsinWithTypoBeforeCallingService() {
        HypotheticalTradeToCreateControllerDto request =
                new HypotheticalTradeToCreateControllerDto("RU000A1038V7", 3, List.of(RiskMetric.Type.DV01));

        InvalidInputException failure = assertThrows(InvalidInputException.class,
                () -> controller.createHypotheticalTrade(UUID.randomUUID(), UUID.randomUUID(), request));

        assertTrue(failure.getMessage().startsWith("Check digit of the ISIN does not match"), failure.getMessage());
        assertTrue(failure.getProbableSolution().startsWith("Please, enter the ISIN of a bond"));
        verifyNoInteractions(hypotheticalTradeService, hypotheticalTradeMapper);
    }

    @Test
    void propagatesForbiddenTradeCreation() {
        UUID userId = UUID.randomUUID();
        UUID scenarioId = UUID.randomUUID();
        HypotheticalTradeToCreateControllerDto request =
                new HypotheticalTradeToCreateControllerDto("RU000A1038V6", 3, List.of(RiskMetric.Type.DV01));
        HypotheticalTradeToCreateServiceDto mapped =
                new HypotheticalTradeToCreateServiceDto("RU000A1038V6", 3, List.of(RiskMetric.Type.DV01));
        IdorException failure = new IdorException("forbidden");
        when(hypotheticalTradeMapper.hypotheticalTradeToCreateControllerToServiceDto(request)).thenReturn(mapped);
        doThrow(failure).when(hypotheticalTradeService).createHypotheticalTrade(userId, scenarioId, mapped);

        assertSame(failure, assertThrows(IdorException.class,
                () -> controller.createHypotheticalTrade(userId, scenarioId, request)));
    }

    @Test
    void updatesTradeUsingMappedBodyAndUserId() {
        UUID userId = UUID.randomUUID();
        UUID tradeId = UUID.randomUUID();
        HypotheticalTradeToUpdateControllerDto request =
                new HypotheticalTradeToUpdateControllerDto(tradeId, "SU26238RMFS4", 5, List.of());
        HypotheticalTradeToUpdateServiceDto mapped =
                new HypotheticalTradeToUpdateServiceDto(userId, tradeId, "SU26238RMFS4", 5, List.of());
        when(hypotheticalTradeMapper.hypotheticalTradeToUpdateControllerToServiceDto(userId, request))
                .thenReturn(mapped);

        controller.updateHypotheticalTrade(userId, request);

        verify(hypotheticalTradeService).updateHypotheticalTrade(mapped);
    }

    @Test
    void rejectsPositionSizeBelowOneBeforeCallingService() {
        HypotheticalTradeToUpdateControllerDto request =
                new HypotheticalTradeToUpdateControllerDto(UUID.randomUUID(), "SU26238RMFS4", 0, List.of());

        InvalidInputException failure = assertThrows(InvalidInputException.class,
                () -> controller.updateHypotheticalTrade(UUID.randomUUID(), request));

        assertEquals("Position size must be positive; positionSize=0", failure.getMessage());
        verifyNoInteractions(hypotheticalTradeService, hypotheticalTradeMapper);
    }

    @Test
    void propagatesMissingTradeOnUpdate() {
        UUID userId = UUID.randomUUID();
        UUID tradeId = UUID.randomUUID();
        HypotheticalTradeToUpdateControllerDto request =
                new HypotheticalTradeToUpdateControllerDto(tradeId, "SU26238RMFS4", 5, List.of());
        HypotheticalTradeToUpdateServiceDto mapped =
                new HypotheticalTradeToUpdateServiceDto(userId, tradeId, "SU26238RMFS4", 5, List.of());
        EntityNotFoundException failure = new EntityNotFoundException("missing trade");
        when(hypotheticalTradeMapper.hypotheticalTradeToUpdateControllerToServiceDto(userId, request))
                .thenReturn(mapped);
        doThrow(failure).when(hypotheticalTradeService).updateHypotheticalTrade(mapped);

        assertSame(failure, assertThrows(EntityNotFoundException.class,
                () -> controller.updateHypotheticalTrade(userId, request)));
    }

    @Test
    void deletesTradeForRequestedUser() {
        UUID userId = UUID.randomUUID();
        UUID tradeId = UUID.randomUUID();

        controller.deleteHypotheticalTrade(userId, tradeId);

        verify(hypotheticalTradeService).deleteHypotheticalTrade(userId, tradeId);
        verifyNoInteractions(hypotheticalTradeMapper);
    }

    @Test
    void propagatesForbiddenTradeDeletion() {
        UUID userId = UUID.randomUUID();
        UUID tradeId = UUID.randomUUID();
        IdorException failure = new IdorException("forbidden");
        doThrow(failure).when(hypotheticalTradeService).deleteHypotheticalTrade(userId, tradeId);

        assertSame(failure, assertThrows(IdorException.class,
                () -> controller.deleteHypotheticalTrade(userId, tradeId)));
    }
}
