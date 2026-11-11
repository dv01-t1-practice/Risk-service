package team.anonyms.stockcalculator.riskmetricservice.service;

import io.quarkus.test.InjectMock;
import io.quarkus.test.component.QuarkusComponentTest;
import jakarta.inject.Inject;
import org.junit.jupiter.api.Test;
import team.anonyms.stockcalculator.riskmetricservice.dto.service.calculatedriskmetric.Dv01CalculationResultDto;
import team.anonyms.stockcalculator.riskmetricservice.dto.service.hypotheticaltrade.HypotheticalTradeResultServiceDto;
import team.anonyms.stockcalculator.riskmetricservice.dto.service.hypotheticaltrade.HypotheticalTradeServiceDto;
import team.anonyms.stockcalculator.riskmetricservice.dto.service.riskmetric.RiskMetricServiceDto;
import team.anonyms.stockcalculator.riskmetricservice.dto.service.scenario.ScenarioResultServiceDto;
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
import static org.mockito.Mockito.doThrow;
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
    void groupsResultsByScenarioTradeInOrder() {
        UUID userId = UUID.randomUUID();
        UUID scenarioId = UUID.randomUUID();
        Scenario scenario = Scenario.builder().id(scenarioId).build();
        HypotheticalTrade first = HypotheticalTrade.builder()
                .id(UUID.randomUUID()).scenario(scenario).isin("RU000A000001").positionSize(3).build();
        HypotheticalTrade second = HypotheticalTrade.builder()
                .id(UUID.randomUUID()).scenario(scenario).isin("RU000A000002").positionSize(5).build();
        when(hypotheticalTradeService.getAllHypotheticalTradesByScenarioId(userId, scenarioId))
                .thenReturn(List.of(
                        new HypotheticalTradeServiceDto(first.getId(), first.getIsin(), 3, List.of()),
                        new HypotheticalTradeServiceDto(second.getId(), second.getIsin(), 5, List.of())
                ));
        when(tradeRepository.findById(first.getId())).thenReturn(first);
        when(tradeRepository.findById(second.getId())).thenReturn(second);
        when(riskMetricRepository.findAllRiskMetricsByHypotheticalTrade(first)).thenReturn(List.of());
        when(riskMetricRepository.findAllRiskMetricsByHypotheticalTrade(second)).thenReturn(List.of());

        ScenarioResultServiceDto result = service.getAllResultsByScenarioId(userId, scenarioId);

        verify(scenarioService).validateUserOnIdorAndReturnScenario(userId, scenarioId);
        assertEquals(scenarioId, result.scenarioId());
        assertEquals(List.of(first.getId(), second.getId()),
                result.scenarioRiskMetrics().stream().map(
                        ScenarioResultServiceDto.RiskMetricResultsForHypotheticalTradeServiceDto::hypotheticalTradeId
                ).toList());
        result.scenarioRiskMetrics().forEach(group -> assertEquals(List.of(), group.hypotheticalTradeResults()));
    }

    @Test
    void returnsEmptyScenarioResultWhenThereAreNoTrades() {
        UUID userId = UUID.randomUUID();
        UUID scenarioId = UUID.randomUUID();
        when(hypotheticalTradeService.getAllHypotheticalTradesByScenarioId(userId, scenarioId))
                .thenReturn(List.of());

        ScenarioResultServiceDto result = service.getAllResultsByScenarioId(userId, scenarioId);

        assertEquals(scenarioId, result.scenarioId());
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
        when(tradeRepository.findById(trade.getId())).thenReturn(trade);
        when(riskMetricRepository.findAllRiskMetricsByHypotheticalTrade(trade)).thenReturn(List.of(existing));
        when(riskMetricRepository.persist(List.of(), trade)).thenReturn(List.of());

        List<RiskMetricServiceDto> result = service.updateRiskMetricsByHypotheticalTradeId(
                userId, trade.getId(), List.of(RiskMetric.Type.DV01));

        assertEquals(List.of(new RiskMetricServiceDto(existing.getId(), RiskMetric.Type.DV01)), result);
        verify(riskMetricRepository).delete(List.of());
        verify(riskMetricRepository).persist(List.of(), trade);
    }

    @Test
    void createsNewlySelectedMetric() {
        UUID userId = UUID.randomUUID();
        HypotheticalTrade trade = trade();
        RiskMetric created = metric(trade);
        when(tradeRepository.findById(trade.getId())).thenReturn(trade);
        when(riskMetricRepository.findAllRiskMetricsByHypotheticalTrade(trade)).thenReturn(List.of());
        when(riskMetricRepository.persist(List.of(RiskMetric.Type.DV01), trade)).thenReturn(List.of(created));

        List<RiskMetricServiceDto> result = service.updateRiskMetricsByHypotheticalTradeId(
                userId, trade.getId(), List.of(RiskMetric.Type.DV01));

        assertEquals(List.of(new RiskMetricServiceDto(created.getId(), RiskMetric.Type.DV01)), result);
        verify(riskMetricRepository).persist(List.of(RiskMetric.Type.DV01), trade);
    }

    @Test
    void deletesMetricRemovedFromSelection() {
        UUID userId = UUID.randomUUID();
        HypotheticalTrade trade = trade();
        RiskMetric existing = metric(trade);
        when(tradeRepository.findById(trade.getId())).thenReturn(trade);
        when(riskMetricRepository.findAllRiskMetricsByHypotheticalTrade(trade)).thenReturn(List.of(existing));
        when(riskMetricRepository.persist(List.of(), trade)).thenReturn(List.of());

        assertEquals(List.of(), service.updateRiskMetricsByHypotheticalTradeId(
                userId, trade.getId(), List.of()));

        verify(riskMetricRepository).delete(List.of(existing));
        verify(riskMetricRepository).persist(List.of(), trade);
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
    }

    private static HypotheticalTrade trade() {
        return HypotheticalTrade.builder()
                .id(UUID.randomUUID())
                .scenario(Scenario.builder().id(UUID.randomUUID()).build())
                .isin("RU000A000001")
                .positionSize(3)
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
