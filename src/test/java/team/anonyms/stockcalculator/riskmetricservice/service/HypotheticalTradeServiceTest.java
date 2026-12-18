package team.anonyms.stockcalculator.riskmetricservice.service;

import io.quarkus.test.InjectMock;
import io.quarkus.test.component.QuarkusComponentTest;
import jakarta.inject.Inject;
import jakarta.persistence.EntityManager;
import jakarta.persistence.EntityNotFoundException;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.InOrder;
import team.anonyms.stockcalculator.riskmetricservice.dto.service.hypotheticaltrade.HypotheticalTradeServiceDto;
import team.anonyms.stockcalculator.riskmetricservice.dto.service.hypotheticaltrade.HypotheticalTradeToCreateServiceDto;
import team.anonyms.stockcalculator.riskmetricservice.dto.service.hypotheticaltrade.HypotheticalTradeToUpdateServiceDto;
import team.anonyms.stockcalculator.riskmetricservice.entity.HypotheticalTrade;
import team.anonyms.stockcalculator.riskmetricservice.entity.RiskMetric;
import team.anonyms.stockcalculator.riskmetricservice.entity.Scenario;
import team.anonyms.stockcalculator.riskmetricservice.exception.IdorException;
import team.anonyms.stockcalculator.riskmetricservice.repository.HypotheticalTradeRepository;
import team.anonyms.stockcalculator.riskmetricservice.repository.RiskMetricRepository;

import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;

@QuarkusComponentTest
class HypotheticalTradeServiceTest {
    private static final String FAILURE = "Instrument is not found on MOEX; isin=SU26238RMFS4";

    @InjectMock
    ScenarioService scenarioService;

    @InjectMock
    HypotheticalTradeRepository hypotheticalTradeRepository;

    @InjectMock
    RiskMetricRepository riskMetricRepository;

    @Inject
    HypotheticalTradeService service;

    @Test
    void returnsTradesWithTheirMetricTypesAndCalculationStatuses() {
        UUID userId = UUID.randomUUID();
        Scenario scenario = scenario();
        HypotheticalTrade first = trade(scenario, "RU000A1038V6", 3);
        HypotheticalTrade second = trade(scenario, "SU26238RMFS4", 5);
        second.markFailed(FAILURE);
        when(scenarioService.validateUserOnIdorAndReturnScenario(userId, scenario.getId())).thenReturn(scenario);
        when(hypotheticalTradeRepository.findAllHypotheticalTradesByScenario(scenario))
                .thenReturn(List.of(first, second));
        when(riskMetricRepository.findAllRiskMetricsByHypotheticalTrade(first))
                .thenReturn(List.of(metric(first)));
        when(riskMetricRepository.findAllRiskMetricsByHypotheticalTrade(second)).thenReturn(List.of());

        List<HypotheticalTradeServiceDto> result =
                service.getAllHypotheticalTradesByScenarioId(userId, scenario.getId());

        assertEquals(List.of(
                new HypotheticalTradeServiceDto(first.getId(), first.getIsin(), 3, List.of(RiskMetric.Type.DV01),
                        HypotheticalTrade.CalculationStatus.CALCULATED, null),
                new HypotheticalTradeServiceDto(second.getId(), second.getIsin(), 5, List.of(),
                        HypotheticalTrade.CalculationStatus.FAILED, FAILURE)
        ), result);
    }

    @Test
    void doesNotListTradesWhenScenarioAccessIsDenied() {
        UUID userId = UUID.randomUUID();
        UUID scenarioId = UUID.randomUUID();
        doThrow(new IdorException("forbidden")).when(scenarioService)
                .validateUserOnIdorAndReturnScenario(userId, scenarioId);

        assertThrows(IdorException.class,
                () -> service.getAllHypotheticalTradesByScenarioId(userId, scenarioId));

        verifyNoInteractions(hypotheticalTradeRepository, riskMetricRepository);
    }

    @Test
    void createsTradeAndRequestedMetric() {
        UUID userId = UUID.randomUUID();
        Scenario scenario = scenario();
        when(scenarioService.validateUserOnIdorAndReturnScenario(userId, scenario.getId())).thenReturn(scenario);
        ArgumentCaptor<HypotheticalTrade> tradeCaptor = ArgumentCaptor.forClass(HypotheticalTrade.class);

        service.createHypotheticalTrade(userId, scenario.getId(),
                new HypotheticalTradeToCreateServiceDto("RU000A1038V6", 3, List.of(RiskMetric.Type.DV01)));

        verify(hypotheticalTradeRepository).persist(tradeCaptor.capture());
        HypotheticalTrade created = tradeCaptor.getValue();
        assertSame(scenario, created.getScenario());
        assertEquals("RU000A1038V6", created.getIsin());
        assertEquals(3, created.getPositionSize());
        assertEquals(HypotheticalTrade.CalculationStatus.CREATED, created.getCalculationStatus());
        verify(riskMetricRepository).persist(List.of(RiskMetric.Type.DV01), created);

        // The new trade is not calculated, so the status of the scenario is derived again under its lock
        InOrder inOrder = inOrder(scenarioService, hypotheticalTradeRepository);
        inOrder.verify(scenarioService).lockScenario(scenario);
        inOrder.verify(hypotheticalTradeRepository).persist(created);
        inOrder.verify(scenarioService).refreshStatus(scenario);
    }

    @Test
    void createsTradeWithoutMetricsWhenSelectionIsEmpty() {
        UUID userId = UUID.randomUUID();
        Scenario scenario = scenario();
        when(scenarioService.validateUserOnIdorAndReturnScenario(userId, scenario.getId())).thenReturn(scenario);
        ArgumentCaptor<HypotheticalTrade> tradeCaptor = ArgumentCaptor.forClass(HypotheticalTrade.class);

        service.createHypotheticalTrade(userId, scenario.getId(),
                new HypotheticalTradeToCreateServiceDto("RU000A1038V6", 3, List.of()));

        verify(hypotheticalTradeRepository).persist(tradeCaptor.capture());
        verify(riskMetricRepository).persist(List.of(), tradeCaptor.getValue());
        verifyNoMoreInteractions(riskMetricRepository);
    }

    @Test
    void doesNotCreateTradeWhenScenarioAccessIsDenied() {
        UUID userId = UUID.randomUUID();
        UUID scenarioId = UUID.randomUUID();
        doThrow(new IdorException("forbidden")).when(scenarioService)
                .validateUserOnIdorAndReturnScenario(userId, scenarioId);

        assertThrows(IdorException.class, () -> service.createHypotheticalTrade(userId, scenarioId,
                new HypotheticalTradeToCreateServiceDto("RU000A1038V6", 3, List.of())));

        verifyNoInteractions(hypotheticalTradeRepository, riskMetricRepository);
        verify(scenarioService, never()).lockScenario(any(Scenario.class));
    }

    @Test
    void changedTradeIsCalculatedAgain() {
        UUID userId = UUID.randomUUID();
        Scenario scenario = scenario();
        HypotheticalTrade trade = trade(scenario, "RU000A1038V6", 3);
        EntityManager entityManager = stubTrade(userId, scenario, trade);

        service.updateHypotheticalTrade(new HypotheticalTradeToUpdateServiceDto(
                userId, trade.getId(), "SU26238RMFS4", 5, List.of(RiskMetric.Type.DV01)));

        assertEquals("SU26238RMFS4", trade.getIsin());
        assertEquals(5, trade.getPositionSize());
        assertEquals(HypotheticalTrade.CalculationStatus.CREATED, trade.getCalculationStatus());

        // The trade is reread under the lock of the scenario: its status may have been changed by a calculation
        InOrder inOrder = inOrder(scenarioService, entityManager);
        inOrder.verify(scenarioService).lockScenario(scenario);
        inOrder.verify(entityManager).refresh(trade);
        inOrder.verify(scenarioService).refreshStatus(scenario);
    }

    @Test
    void changedPositionSizeAloneMakesTradeNotCalculated() {
        UUID userId = UUID.randomUUID();
        Scenario scenario = scenario();
        HypotheticalTrade trade = trade(scenario, "RU000A1038V6", 3);
        stubTrade(userId, scenario, trade);

        service.updateHypotheticalTrade(new HypotheticalTradeToUpdateServiceDto(
                userId, trade.getId(), "RU000A1038V6", 4, List.of()));

        assertEquals(4, trade.getPositionSize());
        assertEquals(HypotheticalTrade.CalculationStatus.CREATED, trade.getCalculationStatus());
    }

    @Test
    void unchangedTradeKeepsCalculatedStatus() {
        UUID userId = UUID.randomUUID();
        Scenario scenario = scenario();
        HypotheticalTrade trade = trade(scenario, "RU000A1038V6", 3);
        stubTrade(userId, scenario, trade);

        service.updateHypotheticalTrade(new HypotheticalTradeToUpdateServiceDto(
                userId, trade.getId(), trade.getIsin(), trade.getPositionSize(), List.of(RiskMetric.Type.DV01)));

        assertEquals(HypotheticalTrade.CalculationStatus.CALCULATED, trade.getCalculationStatus());
        verify(scenarioService).refreshStatus(scenario);
    }

    @Test
    void isinInOtherCaseIsTheSameInstrument() {
        UUID userId = UUID.randomUUID();
        Scenario scenario = scenario();
        // Trades created before ISINs were normalized may have them in lower case
        HypotheticalTrade trade = trade(scenario, "ru000a1038v6", 3);
        stubTrade(userId, scenario, trade);

        service.updateHypotheticalTrade(new HypotheticalTradeToUpdateServiceDto(
                userId, trade.getId(), "RU000A1038V6", 3, List.of()));

        assertEquals("RU000A1038V6", trade.getIsin());
        assertEquals(HypotheticalTrade.CalculationStatus.CALCULATED, trade.getCalculationStatus());
    }

    @Test
    void rejectsUpdateOfMissingTrade() {
        UUID tradeId = UUID.randomUUID();

        assertThrows(EntityNotFoundException.class, () -> service.updateHypotheticalTrade(
                new HypotheticalTradeToUpdateServiceDto(
                        UUID.randomUUID(), tradeId, "RU000A1038V6", 3, List.of())));

        verifyNoInteractions(scenarioService, riskMetricRepository);
        verify(hypotheticalTradeRepository, never()).persist(any(HypotheticalTrade.class));
    }

    @Test
    void doesNotModifyAnotherUsersTrade() {
        UUID userId = UUID.randomUUID();
        Scenario scenario = scenario();
        HypotheticalTrade trade = trade(scenario, "RU000A1038V6", 3);
        when(hypotheticalTradeRepository.findById(trade.getId())).thenReturn(trade);
        doThrow(new IdorException("forbidden")).when(scenarioService)
                .validateUserOnIdorAndReturnScenario(userId, scenario.getId());

        assertThrows(IdorException.class, () -> service.updateHypotheticalTrade(
                new HypotheticalTradeToUpdateServiceDto(
                        userId, trade.getId(), "SU26238RMFS4", 5, List.of())));

        assertEquals("RU000A1038V6", trade.getIsin());
        assertEquals(3, trade.getPositionSize());
        assertEquals(HypotheticalTrade.CalculationStatus.CALCULATED, trade.getCalculationStatus());
        verify(scenarioService, never()).lockScenario(any(Scenario.class));
        verify(scenarioService, never()).refreshStatus(any());
    }

    @Test
    void deletesOwnedTradeWithItsRiskMetrics() {
        UUID userId = UUID.randomUUID();
        Scenario scenario = scenario();
        HypotheticalTrade trade = trade(scenario, "RU000A1038V6", 3);
        when(hypotheticalTradeRepository.findById(trade.getId())).thenReturn(trade);
        when(scenarioService.validateUserOnIdorAndReturnScenario(userId, scenario.getId())).thenReturn(scenario);

        service.deleteHypotheticalTrade(userId, trade.getId());

        // Risk metrics reference the trade, so they are deleted first; the scenario may be calculated without it
        InOrder inOrder = inOrder(scenarioService, riskMetricRepository, hypotheticalTradeRepository);
        inOrder.verify(scenarioService).lockScenario(scenario);
        inOrder.verify(riskMetricRepository).deleteAllByHypotheticalTrade(trade);
        inOrder.verify(hypotheticalTradeRepository).delete(trade);
        inOrder.verify(scenarioService).refreshStatus(scenario);
    }

    @Test
    void doesNotDeleteMissingTrade() {
        UUID tradeId = UUID.randomUUID();

        assertThrows(EntityNotFoundException.class,
                () -> service.deleteHypotheticalTrade(UUID.randomUUID(), tradeId));

        verify(hypotheticalTradeRepository, never()).delete(any(HypotheticalTrade.class));
        verifyNoInteractions(scenarioService, riskMetricRepository);
    }

    @Test
    void doesNotDeleteAnotherUsersTrade() {
        UUID userId = UUID.randomUUID();
        Scenario scenario = scenario();
        HypotheticalTrade trade = trade(scenario, "RU000A1038V6", 3);
        when(hypotheticalTradeRepository.findById(trade.getId())).thenReturn(trade);
        doThrow(new IdorException("forbidden")).when(scenarioService)
                .validateUserOnIdorAndReturnScenario(userId, scenario.getId());

        assertThrows(IdorException.class, () -> service.deleteHypotheticalTrade(userId, trade.getId()));

        verify(hypotheticalTradeRepository, never()).delete(any(HypotheticalTrade.class));
        verifyNoInteractions(riskMetricRepository);
    }

    /**
     * The trade is found and belongs to the user
     *
     * @return the entity manager the trade is reread with
     */
    private EntityManager stubTrade(UUID userId, Scenario scenario, HypotheticalTrade trade) {
        EntityManager entityManager = mock(EntityManager.class);
        when(hypotheticalTradeRepository.findById(trade.getId())).thenReturn(trade);
        when(hypotheticalTradeRepository.getEntityManager()).thenReturn(entityManager);
        when(scenarioService.validateUserOnIdorAndReturnScenario(userId, scenario.getId())).thenReturn(scenario);

        return entityManager;
    }

    private static Scenario scenario() {
        return Scenario.builder()
                .id(UUID.randomUUID())
                .status(Scenario.ScenarioStatus.CALCULATED)
                .build();
    }

    /**
     * A trade whose risk metrics are calculated
     */
    private static HypotheticalTrade trade(Scenario scenario, String isin, int positionSize) {
        return HypotheticalTrade.builder()
                .id(UUID.randomUUID())
                .scenario(scenario)
                .isin(isin)
                .positionSize(positionSize)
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
