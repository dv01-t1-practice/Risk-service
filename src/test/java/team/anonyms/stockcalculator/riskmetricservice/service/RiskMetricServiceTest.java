package team.anonyms.stockcalculator.riskmetricservice.service;

import io.quarkus.test.InjectMock;
import io.quarkus.test.component.QuarkusComponentTest;
import jakarta.inject.Inject;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.Test;
import org.mockito.InOrder;
import team.anonyms.stockcalculator.riskmetricservice.dto.service.calculatedriskmetric.Dv01CalculationResultDto;
import team.anonyms.stockcalculator.riskmetricservice.dto.service.hypotheticaltrade.HypotheticalTradeResultServiceDto;
import team.anonyms.stockcalculator.riskmetricservice.dto.service.hypotheticaltrade.HypotheticalTradeServiceDto;
import team.anonyms.stockcalculator.riskmetricservice.dto.service.riskmetric.RiskMetricServiceDto;
import team.anonyms.stockcalculator.riskmetricservice.dto.service.scenario.ScenarioResultServiceDto;
import team.anonyms.stockcalculator.riskmetricservice.dto.service.scenario.ScenarioResultServiceDto.RiskMetricResultsForHypotheticalTradeServiceDto;
import team.anonyms.stockcalculator.riskmetricservice.entity.HypotheticalTrade;
import team.anonyms.stockcalculator.riskmetricservice.entity.RiskMetric;
import team.anonyms.stockcalculator.riskmetricservice.entity.RiskMetricCalculationResult;
import team.anonyms.stockcalculator.riskmetricservice.entity.Scenario;
import team.anonyms.stockcalculator.riskmetricservice.entity.riskmetric.Dv01CalculationResult;
import team.anonyms.stockcalculator.riskmetricservice.exception.IdorException;
import team.anonyms.stockcalculator.riskmetricservice.repository.HypotheticalTradeRepository;
import team.anonyms.stockcalculator.riskmetricservice.repository.RiskMetricCalculationResultRepository;
import team.anonyms.stockcalculator.riskmetricservice.repository.RiskMetricRepository;
import team.anonyms.stockcalculator.riskmetricservice.repository.riskmetric.Dv01CalculationResultRepository;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@QuarkusComponentTest
class RiskMetricServiceTest {
    @InjectMock
    ScenarioService scenarioService;

    @InjectMock
    HypotheticalTradeService hypotheticalTradeService;

    @InjectMock
    RiskMetricRepository riskMetricRepository;

    @InjectMock
    RiskMetricCalculationResultRepository resultRepository;

    @InjectMock
    Dv01CalculationResultRepository dv01ResultRepository;

    @InjectMock
    HypotheticalTradeRepository tradeRepository;

    @Inject
    RiskMetricService service;

    @Test
    void returnsDv01ResultWithItsCalculationDetails() {
        UUID userId = UUID.randomUUID();
        HypotheticalTrade trade = trade();
        RiskMetric metric = metric(trade);
        UUID snapshotId = UUID.randomUUID();
        Instant calculatedAt = Instant.parse("2026-01-01T00:00:00Z");
        RiskMetricCalculationResult result = RiskMetricCalculationResult.builder()
                .riskMetricId(metric.getId())
                .instrumentSnapshotId(snapshotId)
                .calculatedAt(calculatedAt)
                .calculatedRiskMetric(new BigDecimal("-2.5"))
                .build();
        Dv01CalculationResult details = Dv01CalculationResult.builder()
                .fairValueInRubles(new BigDecimal("1000"))
                .appliedConvexity(new BigDecimal("0.0000002"))
                .appliedModifiedDuration(new BigDecimal("-0.0004"))
                .build();
        when(tradeRepository.findById(trade.getId())).thenReturn(trade);
        when(riskMetricRepository.findAllRiskMetricsByHypotheticalTrade(trade)).thenReturn(List.of(metric));
        when(resultRepository.findById(metric.getId())).thenReturn(result);
        when(dv01ResultRepository.findById(metric.getId())).thenReturn(details);

        List<HypotheticalTradeResultServiceDto> results =
                service.getAllResultsByHypotheticalTradeId(userId, trade.getId());

        verify(scenarioService).validateUserOnIdor(userId, trade.getScenario());
        assertEquals(1, results.size());
        HypotheticalTradeResultServiceDto mapped = results.getFirst();
        assertEquals(snapshotId, mapped.instrumentSnapshotId());
        assertEquals(calculatedAt, mapped.calculatedAt());
        assertEquals(RiskMetric.Type.DV01, mapped.calculatedRiskMetric().type());
        assertEquals(new BigDecimal("-2.5"), mapped.calculatedRiskMetric().calculatedRiskMetric());
        Dv01CalculationResultDto mappedDetails = assertInstanceOf(
                Dv01CalculationResultDto.class, mapped.calculatedRiskMetric().riskMetricResultDetails());
        assertEquals(new BigDecimal("1000"), mappedDetails.getFairValueInRubles());
        assertEquals(new BigDecimal("0.0000002"), mappedDetails.getAppliedConvexity());
        assertEquals(new BigDecimal("-0.0004"), mappedDetails.getAppliedModifiedDuration());
    }

    @Test
    void returnsNoResultOfMetricNotCalculatedYet() {
        UUID userId = UUID.randomUUID();
        HypotheticalTrade trade = trade();
        when(tradeRepository.findById(trade.getId())).thenReturn(trade);
        when(riskMetricRepository.findAllRiskMetricsByHypotheticalTrade(trade)).thenReturn(List.of(metric(trade)));

        assertEquals(List.of(), service.getAllResultsByHypotheticalTradeId(userId, trade.getId()));
        verifyNoInteractions(dv01ResultRepository);
    }

    @Test
    void returnsEmptyResultWhenTradeHasNoMetrics() {
        UUID userId = UUID.randomUUID();
        HypotheticalTrade trade = trade();
        when(tradeRepository.findById(trade.getId())).thenReturn(trade);
        when(riskMetricRepository.findAllRiskMetricsByHypotheticalTrade(trade)).thenReturn(List.of());

        assertEquals(List.of(), service.getAllResultsByHypotheticalTradeId(userId, trade.getId()));
        verifyNoInteractions(resultRepository, dv01ResultRepository);
    }

    @Test
    void doesNotExposeAnotherUsersTradeResult() {
        UUID userId = UUID.randomUUID();
        HypotheticalTrade trade = trade();
        when(tradeRepository.findById(trade.getId())).thenReturn(trade);
        doThrow(new IdorException("forbidden")).when(scenarioService)
                .validateUserOnIdor(userId, trade.getScenario());

        assertThrows(IdorException.class,
                () -> service.getAllResultsByHypotheticalTradeId(userId, trade.getId()));

        verifyNoInteractions(riskMetricRepository, resultRepository, dv01ResultRepository);
    }

    @Test
    void groupsResultsByScenarioTradeInOrderWithTheirStatuses() {
        UUID userId = UUID.randomUUID();
        Scenario scenario = Scenario.builder()
                .id(UUID.randomUUID())
                .status(Scenario.ScenarioStatus.CALCULATED)
                .build();
        HypotheticalTrade first = HypotheticalTrade.builder()
                .id(UUID.randomUUID()).scenario(scenario).isin("RU000A1038V6").positionSize(3).build();
        HypotheticalTrade second = HypotheticalTrade.builder()
                .id(UUID.randomUUID()).scenario(scenario).isin("SU26238RMFS4").positionSize(5).build();
        String failure = "Instrument is not found on MOEX; isin=SU26238RMFS4";
        when(scenarioService.validateUserOnIdorAndReturnScenario(userId, scenario.getId())).thenReturn(scenario);
        when(hypotheticalTradeService.getAllHypotheticalTradesByScenarioId(userId, scenario.getId()))
                .thenReturn(List.of(
                        new HypotheticalTradeServiceDto(first.getId(), first.getIsin(), 3, List.of(),
                                HypotheticalTrade.CalculationStatus.CALCULATED, null),
                        new HypotheticalTradeServiceDto(second.getId(), second.getIsin(), 5, List.of(),
                                HypotheticalTrade.CalculationStatus.FAILED, failure)
                ));
        when(tradeRepository.findById(first.getId())).thenReturn(first);
        when(tradeRepository.findById(second.getId())).thenReturn(second);
        when(riskMetricRepository.findAllRiskMetricsByHypotheticalTrade(first)).thenReturn(List.of());
        when(riskMetricRepository.findAllRiskMetricsByHypotheticalTrade(second)).thenReturn(List.of());

        ScenarioResultServiceDto result = service.getAllResultsByScenarioId(userId, scenario.getId());

        assertEquals(scenario.getId(), result.scenarioId());
        assertEquals(Scenario.ScenarioStatus.CALCULATED, result.status());
        assertEquals(List.of(
                new RiskMetricResultsForHypotheticalTradeServiceDto(
                        first.getId(), HypotheticalTrade.CalculationStatus.CALCULATED, null, List.of()),
                new RiskMetricResultsForHypotheticalTradeServiceDto(
                        second.getId(), HypotheticalTrade.CalculationStatus.FAILED, failure, List.of())
        ), result.scenarioRiskMetrics());
    }

    @Test
    void returnsEmptyScenarioResultWhenThereAreNoTrades() {
        UUID userId = UUID.randomUUID();
        Scenario scenario = Scenario.builder()
                .id(UUID.randomUUID())
                .status(Scenario.ScenarioStatus.CREATED)
                .build();
        when(scenarioService.validateUserOnIdorAndReturnScenario(userId, scenario.getId())).thenReturn(scenario);
        when(hypotheticalTradeService.getAllHypotheticalTradesByScenarioId(userId, scenario.getId()))
                .thenReturn(List.of());

        ScenarioResultServiceDto result = service.getAllResultsByScenarioId(userId, scenario.getId());

        assertEquals(scenario.getId(), result.scenarioId());
        assertEquals(Scenario.ScenarioStatus.CREATED, result.status());
        assertEquals(List.of(), result.scenarioRiskMetrics());
        verifyNoInteractions(tradeRepository, riskMetricRepository, resultRepository, dv01ResultRepository);
    }

    @Test
    void doesNotReadAnotherUsersScenarioResults() {
        UUID userId = UUID.randomUUID();
        UUID scenarioId = UUID.randomUUID();
        doThrow(new IdorException("forbidden")).when(scenarioService)
                .validateUserOnIdorAndReturnScenario(userId, scenarioId);

        assertThrows(IdorException.class, () -> service.getAllResultsByScenarioId(userId, scenarioId));

        verifyNoInteractions(hypotheticalTradeService, tradeRepository, riskMetricRepository,
                resultRepository, dv01ResultRepository);
    }

    @Test
    void keepsAlreadySelectedMetricWithoutCreatingAnother() {
        UUID userId = UUID.randomUUID();
        HypotheticalTrade trade = trade();
        RiskMetric existing = metric(trade);
        EntityManager entityManager = stubTrade(trade);
        when(riskMetricRepository.findAllRiskMetricsByHypotheticalTrade(trade)).thenReturn(List.of(existing));
        when(riskMetricRepository.persist(List.of(), trade)).thenReturn(List.of());

        List<RiskMetricServiceDto> result = service.updateRiskMetricsByHypotheticalTradeId(
                userId, trade.getId(), List.of(RiskMetric.Type.DV01));

        assertEquals(List.of(new RiskMetricServiceDto(existing.getId(), RiskMetric.Type.DV01)), result);
        verify(riskMetricRepository).deleteWithResults(List.of());
        verify(riskMetricRepository).persist(List.of(), trade);
        // Nothing new to calculate: the trade keeps its results and status
        assertEquals(HypotheticalTrade.CalculationStatus.CALCULATED, trade.getCalculationStatus());
        verify(scenarioService, never()).refreshStatus(any());

        // The trade is reread under the lock of the scenario: its status may have been changed by a calculation
        InOrder inOrder = inOrder(scenarioService, entityManager);
        inOrder.verify(scenarioService).validateUserOnIdor(userId, trade.getScenario());
        inOrder.verify(scenarioService).lockScenario(trade.getScenario());
        inOrder.verify(entityManager).refresh(trade);
    }

    @Test
    void createsNewlySelectedMetricAndCalculatesTradeAgain() {
        UUID userId = UUID.randomUUID();
        HypotheticalTrade trade = trade();
        RiskMetric created = metric(trade);
        stubTrade(trade);
        when(riskMetricRepository.findAllRiskMetricsByHypotheticalTrade(trade)).thenReturn(List.of());
        when(riskMetricRepository.persist(List.of(RiskMetric.Type.DV01), trade)).thenReturn(List.of(created));

        List<RiskMetricServiceDto> result = service.updateRiskMetricsByHypotheticalTradeId(
                userId, trade.getId(), List.of(RiskMetric.Type.DV01));

        assertEquals(List.of(new RiskMetricServiceDto(created.getId(), RiskMetric.Type.DV01)), result);
        verify(riskMetricRepository).persist(List.of(RiskMetric.Type.DV01), trade);
        // The new metric is not calculated yet
        assertEquals(HypotheticalTrade.CalculationStatus.CREATED, trade.getCalculationStatus());
        verify(scenarioService).refreshStatus(trade.getScenario());
    }

    @Test
    void deletesMetricRemovedFromSelectionWithItsResults() {
        UUID userId = UUID.randomUUID();
        HypotheticalTrade trade = trade();
        RiskMetric existing = metric(trade);
        stubTrade(trade);
        when(riskMetricRepository.findAllRiskMetricsByHypotheticalTrade(trade)).thenReturn(List.of(existing));
        when(riskMetricRepository.persist(List.of(), trade)).thenReturn(List.of());

        assertEquals(List.of(), service.updateRiskMetricsByHypotheticalTradeId(
                userId, trade.getId(), List.of()));

        verify(riskMetricRepository).deleteWithResults(List.of(existing));
        verify(riskMetricRepository).persist(List.of(), trade);
        assertEquals(HypotheticalTrade.CalculationStatus.CALCULATED, trade.getCalculationStatus());
    }

    @Test
    void doesNotChangeAnotherUsersMetrics() {
        UUID userId = UUID.randomUUID();
        HypotheticalTrade trade = trade();
        when(tradeRepository.findById(trade.getId())).thenReturn(trade);
        doThrow(new IdorException("forbidden")).when(scenarioService)
                .validateUserOnIdor(userId, trade.getScenario());

        assertThrows(IdorException.class, () -> service.updateRiskMetricsByHypotheticalTradeId(
                userId, trade.getId(), List.of(RiskMetric.Type.DV01)));

        verifyNoInteractions(riskMetricRepository);
        verify(scenarioService, never()).lockScenario(any(Scenario.class));
    }

    /**
     * @return the entity manager the trade is reread with
     */
    private EntityManager stubTrade(HypotheticalTrade trade) {
        EntityManager entityManager = mock(EntityManager.class);
        when(tradeRepository.findById(trade.getId())).thenReturn(trade);
        when(tradeRepository.getEntityManager()).thenReturn(entityManager);

        return entityManager;
    }

    /**
     * A trade whose risk metrics are calculated
     */
    private static HypotheticalTrade trade() {
        return HypotheticalTrade.builder()
                .id(UUID.randomUUID())
                .scenario(Scenario.builder().id(UUID.randomUUID()).build())
                .isin("RU000A1038V6")
                .positionSize(3)
                .calculationStatus(HypotheticalTrade.CalculationStatus.CALCULATED)
                .build();
    }

    private static RiskMetric metric(HypotheticalTrade trade) {
        return RiskMetric.builder()
                .id(UUID.randomUUID())
                .hypotheticalTrade(trade)
                .type(RiskMetric.Type.DV01)
                .build();
    }
}
