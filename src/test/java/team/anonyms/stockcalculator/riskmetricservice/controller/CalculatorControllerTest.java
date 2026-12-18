package team.anonyms.stockcalculator.riskmetricservice.controller;

import io.quarkus.test.InjectMock;
import io.quarkus.test.component.QuarkusComponentTest;
import jakarta.inject.Inject;
import jakarta.persistence.EntityNotFoundException;
import org.junit.jupiter.api.Test;
import team.anonyms.stockcalculator.riskmetricservice.dto.controller.hypotheticaltrade.HypotheticalTradeResultControllerDto;
import team.anonyms.stockcalculator.riskmetricservice.dto.controller.scenario.ScenarioResultControllerDto;
import team.anonyms.stockcalculator.riskmetricservice.dto.service.hypotheticaltrade.HypotheticalTradeResultServiceDto;
import team.anonyms.stockcalculator.riskmetricservice.dto.service.scenario.ScenarioResultServiceDto;
import team.anonyms.stockcalculator.riskmetricservice.entity.Scenario;
import team.anonyms.stockcalculator.riskmetricservice.exception.IdorException;
import team.anonyms.stockcalculator.riskmetricservice.exception.InvalidInputException;
import team.anonyms.stockcalculator.riskmetricservice.mapper.HypotheticalTradeMapper;
import team.anonyms.stockcalculator.riskmetricservice.mapper.ScenarioMapper;
import team.anonyms.stockcalculator.riskmetricservice.service.RiskMetricCalculationService;
import team.anonyms.stockcalculator.riskmetricservice.service.RiskMetricService;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@QuarkusComponentTest
class CalculatorControllerTest {
    @InjectMock
    RiskMetricService riskMetricService;

    @InjectMock
    RiskMetricCalculationService riskMetricCalculationService;

    @InjectMock
    HypotheticalTradeMapper hypotheticalTradeMapper;

    @InjectMock
    ScenarioMapper scenarioMapper;

    @Inject
    CalculatorController calculatorController;

    @Test
    void returnsScenarioResult() {
        UUID userId = UUID.randomUUID();
        UUID scenarioId = UUID.randomUUID();
        ScenarioResultServiceDto serviceResult =
                new ScenarioResultServiceDto(scenarioId, Scenario.ScenarioStatus.PARSING, List.of());
        ScenarioResultControllerDto controllerResult =
                new ScenarioResultControllerDto(scenarioId, Scenario.ScenarioStatus.PARSING, List.of());
        when(riskMetricService.getAllResultsByScenarioId(userId, scenarioId)).thenReturn(serviceResult);
        when(scenarioMapper.scenarioResultServiceToControllerDto(serviceResult)).thenReturn(controllerResult);

        ScenarioResultControllerDto result = calculatorController.getCalculationResultByScenarioId(userId, scenarioId);

        assertSame(controllerResult, result);
        verify(riskMetricService).getAllResultsByScenarioId(userId, scenarioId);
        verify(scenarioMapper).scenarioResultServiceToControllerDto(serviceResult);
    }

    @Test
    void returnsTradeResultsInServiceOrder() {
        UUID userId = UUID.randomUUID();
        UUID tradeId = UUID.randomUUID();
        HypotheticalTradeResultServiceDto first = new HypotheticalTradeResultServiceDto(
                UUID.randomUUID(), Instant.parse("2026-01-01T00:00:00Z"), null);
        HypotheticalTradeResultServiceDto second = new HypotheticalTradeResultServiceDto(
                UUID.randomUUID(), Instant.parse("2026-01-02T00:00:00Z"), null);
        HypotheticalTradeResultControllerDto firstDto = new HypotheticalTradeResultControllerDto(
                first.instrumentSnapshotId(), first.calculatedAt(), null);
        HypotheticalTradeResultControllerDto secondDto = new HypotheticalTradeResultControllerDto(
                second.instrumentSnapshotId(), second.calculatedAt(), null);
        when(riskMetricService.getAllResultsByHypotheticalTradeId(userId, tradeId))
                .thenReturn(List.of(first, second));
        when(hypotheticalTradeMapper.hypotheticalTradeResultServiceToControllerDto(first)).thenReturn(firstDto);
        when(hypotheticalTradeMapper.hypotheticalTradeResultServiceToControllerDto(second)).thenReturn(secondDto);

        List<HypotheticalTradeResultControllerDto> result =
                calculatorController.getCalculationResultByHypotheticalTradeId(userId, tradeId);

        assertEquals(List.of(firstDto, secondDto), result);
    }

    @Test
    void returnsEmptyTradeResultsWithoutMapping() {
        UUID userId = UUID.randomUUID();
        UUID tradeId = UUID.randomUUID();
        when(riskMetricService.getAllResultsByHypotheticalTradeId(userId, tradeId)).thenReturn(List.of());

        assertEquals(List.of(), calculatorController.getCalculationResultByHypotheticalTradeId(userId, tradeId));
        verifyNoInteractions(hypotheticalTradeMapper);
    }

    @Test
    void startsCalculationForOneTrade() {
        UUID userId = UUID.randomUUID();
        UUID tradeId = UUID.randomUUID();

        calculatorController.calculateRiskMetricsForHypotheticalTrade(userId, tradeId);

        verify(riskMetricCalculationService).calculateHypotheticalTrade(userId, tradeId);
    }

    @Test
    void startsCalculationForScenario() {
        UUID userId = UUID.randomUUID();
        UUID scenarioId = UUID.randomUUID();

        calculatorController.calculateRiskMetricsFroScenario(userId, scenarioId);

        verify(riskMetricCalculationService).calculateScenario(userId, scenarioId);
    }

    @Test
    void rejectsCalculationWithoutIdInBody() {
        UUID userId = UUID.randomUUID();

        InvalidInputException tradeFailure = assertThrows(InvalidInputException.class,
                () -> calculatorController.calculateRiskMetricsForHypotheticalTrade(userId, null));
        InvalidInputException scenarioFailure = assertThrows(InvalidInputException.class,
                () -> calculatorController.calculateRiskMetricsFroScenario(userId, null));

        assertEquals(
                "Body must be hypotheticalTradeId as a JSON string, e.g. \"3fa85f64-5717-4562-b3fc-2c963f66afa6\"",
                tradeFailure.getMessage()
        );
        assertEquals(
                "Body must be scenarioId as a JSON string, e.g. \"3fa85f64-5717-4562-b3fc-2c963f66afa6\"",
                scenarioFailure.getMessage()
        );
        verifyNoInteractions(riskMetricCalculationService);
    }

    @Test
    void rejectsReadingAnotherUsersScenarioBeforeMapping() {
        UUID userId = UUID.randomUUID();
        UUID scenarioId = UUID.randomUUID();
        IdorException failure = new IdorException("forbidden");
        when(riskMetricService.getAllResultsByScenarioId(userId, scenarioId)).thenThrow(failure);

        assertSame(failure, assertThrows(IdorException.class,
                () -> calculatorController.getCalculationResultByScenarioId(userId, scenarioId)));
        verifyNoInteractions(scenarioMapper);
    }

    @Test
    void rejectsReadingAnotherUsersTradeBeforeMapping() {
        UUID userId = UUID.randomUUID();
        UUID tradeId = UUID.randomUUID();
        IdorException failure = new IdorException("forbidden");
        when(riskMetricService.getAllResultsByHypotheticalTradeId(userId, tradeId)).thenThrow(failure);

        assertSame(failure, assertThrows(IdorException.class,
                () -> calculatorController.getCalculationResultByHypotheticalTradeId(userId, tradeId)));
        verifyNoInteractions(hypotheticalTradeMapper);
    }

    @Test
    void rejectsCalculationForMissingTrade() {
        UUID userId = UUID.randomUUID();
        UUID tradeId = UUID.randomUUID();
        EntityNotFoundException failure = new EntityNotFoundException("trade not found");
        doThrow(failure).when(riskMetricCalculationService).calculateHypotheticalTrade(userId, tradeId);

        assertSame(failure, assertThrows(EntityNotFoundException.class,
                () -> calculatorController.calculateRiskMetricsForHypotheticalTrade(userId, tradeId)));
    }

    @Test
    void rejectsCalculationForAnotherUsersScenario() {
        UUID userId = UUID.randomUUID();
        UUID scenarioId = UUID.randomUUID();
        IdorException failure = new IdorException("forbidden");
        doThrow(failure).when(riskMetricCalculationService).calculateScenario(userId, scenarioId);

        assertSame(failure, assertThrows(IdorException.class,
                () -> calculatorController.calculateRiskMetricsFroScenario(userId, scenarioId)));
    }
}
