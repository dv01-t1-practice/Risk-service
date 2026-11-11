package team.anonyms.stockcalculator.riskmetricservice.service;

import io.quarkus.test.InjectMock;
import io.quarkus.test.component.QuarkusComponentTest;
import jakarta.inject.Inject;
import jakarta.persistence.EntityNotFoundException;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import team.anonyms.stockcalculator.riskmetricservice.dto.service.hypotheticaltrade.HypotheticalTradeServiceDto;
import team.anonyms.stockcalculator.riskmetricservice.dto.service.hypotheticaltrade.HypotheticalTradeToCreateServiceDto;
import team.anonyms.stockcalculator.riskmetricservice.dto.service.hypotheticaltrade.HypotheticalTradeToUpdateServiceDto;
import team.anonyms.stockcalculator.riskmetricservice.entity.HypotheticalTrade;
import team.anonyms.stockcalculator.riskmetricservice.entity.RiskMetric;
import team.anonyms.stockcalculator.riskmetricservice.entity.Scenario;
import team.anonyms.stockcalculator.riskmetricservice.exception.IdorException;
import team.anonyms.stockcalculator.riskmetricservice.repository.HypotheticalTradeRepository;
import team.anonyms.stockcalculator.riskmetricservice.repository.RiskMetricRepository;
import team.anonyms.stockcalculator.riskmetricservice.repository.ScenarioRepository;

import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@QuarkusComponentTest
class HypotheticalTradeServiceTest {
    @InjectMock
    ScenarioService scenarioService;

    @InjectMock
    HypotheticalTradeRepository hypotheticalTradeRepository;

    @InjectMock
    ScenarioRepository scenarioRepository;

    @InjectMock
    RiskMetricRepository riskMetricRepository;

    @Inject
    HypotheticalTradeService service;

    @Test
    void returnsTradesWithTheirMetricTypes() {
        UUID userId = UUID.randomUUID();
        Scenario scenario = scenario();
        HypotheticalTrade first = trade(scenario, "RU000A000001", 3);
        HypotheticalTrade second = trade(scenario, "RU000A000002", 5);
        when(scenarioService.validateUserOnIdorAndReturnScenario(userId, scenario.getId())).thenReturn(scenario);
        when(hypotheticalTradeRepository.findAllHypotheticalTradesByScenario(scenario))
                .thenReturn(List.of(first, second));
        when(riskMetricRepository.findAllRiskMetricsByHypotheticalTrade(first))
                .thenReturn(List.of(metric(first)));
        when(riskMetricRepository.findAllRiskMetricsByHypotheticalTrade(second)).thenReturn(List.of());

        List<HypotheticalTradeServiceDto> result =
                service.getAllHypotheticalTradesByScenarioId(userId, scenario.getId());

        assertEquals(List.of(
                new HypotheticalTradeServiceDto(first.getId(), first.getIsin(), 3, List.of(RiskMetric.Type.DV01)),
                new HypotheticalTradeServiceDto(second.getId(), second.getIsin(), 5, List.of())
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
        HypotheticalTradeToCreateServiceDto request =
                new HypotheticalTradeToCreateServiceDto("RU000A000001", 3, List.of(RiskMetric.Type.DV01));
        ArgumentCaptor<HypotheticalTrade> tradeCaptor = ArgumentCaptor.forClass(HypotheticalTrade.class);
        ArgumentCaptor<RiskMetric> metricCaptor = ArgumentCaptor.forClass(RiskMetric.class);

        service.createHypotheticalTrade(userId, scenario.getId(), request);

        verify(hypotheticalTradeRepository).persist(tradeCaptor.capture());
        verify(riskMetricRepository).persist(metricCaptor.capture());
        HypotheticalTrade created = tradeCaptor.getValue();
        assertSame(scenario, created.getScenario());
        assertEquals("RU000A000001", created.getIsin());
        assertEquals(3, created.getPositionSize());
        assertSame(created, metricCaptor.getValue().getHypotheticalTrade());
        assertEquals(RiskMetric.Type.DV01, metricCaptor.getValue().getType());
    }

    @Test
    void createsTradeWithoutMetricsWhenSelectionIsEmpty() {
        UUID userId = UUID.randomUUID();
        Scenario scenario = scenario();
        when(scenarioService.validateUserOnIdorAndReturnScenario(userId, scenario.getId())).thenReturn(scenario);

        service.createHypotheticalTrade(userId, scenario.getId(),
                new HypotheticalTradeToCreateServiceDto("RU000A000001", 3, List.of()));

        verify(hypotheticalTradeRepository).persist(any(HypotheticalTrade.class));
        verifyNoInteractions(riskMetricRepository);
    }

    @Test
    void doesNotCreateTradeWhenScenarioAccessIsDenied() {
        UUID userId = UUID.randomUUID();
        UUID scenarioId = UUID.randomUUID();
        doThrow(new IdorException("forbidden")).when(scenarioService)
                .validateUserOnIdorAndReturnScenario(userId, scenarioId);

        assertThrows(IdorException.class, () -> service.createHypotheticalTrade(userId, scenarioId,
                new HypotheticalTradeToCreateServiceDto("RU000A000001", 3, List.of())));

        verifyNoInteractions(hypotheticalTradeRepository, riskMetricRepository);
    }

    @Test
    void changingTradeInvalidatesCalculatedScenario() {
        UUID userId = UUID.randomUUID();
        Scenario scenario = scenario();
        HypotheticalTrade trade = trade(scenario, "RU000A000001", 3);
        when(hypotheticalTradeRepository.findById(trade.getId())).thenReturn(trade);
        when(scenarioService.validateUserOnIdorAndReturnScenario(userId, scenario.getId())).thenReturn(scenario);

        service.updateHypotheticalTrade(new HypotheticalTradeToUpdateServiceDto(
                userId, trade.getId(), "RU000A000002", 5, List.of(RiskMetric.Type.DV01)));

        assertEquals("RU000A000002", trade.getIsin());
        assertEquals(5, trade.getPositionSize());
        assertEquals(Scenario.ScenarioStatus.CREATED, scenario.getStatus());
        verify(hypotheticalTradeRepository).persist(trade);
        verify(scenarioRepository).persist(scenario);
    }

    @Test
    void unchangedTradeKeepsCalculatedStatus() {
        UUID userId = UUID.randomUUID();
        Scenario scenario = scenario();
        HypotheticalTrade trade = trade(scenario, "RU000A000001", 3);
        when(hypotheticalTradeRepository.findById(trade.getId())).thenReturn(trade);
        when(scenarioService.validateUserOnIdorAndReturnScenario(userId, scenario.getId())).thenReturn(scenario);

        service.updateHypotheticalTrade(new HypotheticalTradeToUpdateServiceDto(
                userId, trade.getId(), trade.getIsin(), trade.getPositionSize(), List.of(RiskMetric.Type.DV01)));

        assertEquals(Scenario.ScenarioStatus.CALCULATED, scenario.getStatus());
        verify(hypotheticalTradeRepository).persist(trade);
    }

    @Test
    void rejectsUpdateOfMissingTrade() {
        UUID tradeId = UUID.randomUUID();

        assertThrows(EntityNotFoundException.class, () -> service.updateHypotheticalTrade(
                new HypotheticalTradeToUpdateServiceDto(
                        UUID.randomUUID(), tradeId, "RU000A000001", 3, List.of())));

        verifyNoInteractions(scenarioService, scenarioRepository, riskMetricRepository);
        verify(hypotheticalTradeRepository, never()).persist(any(HypotheticalTrade.class));
    }

    @Test
    void doesNotModifyAnotherUsersTrade() {
        UUID userId = UUID.randomUUID();
        Scenario scenario = scenario();
        HypotheticalTrade trade = trade(scenario, "RU000A000001", 3);
        when(hypotheticalTradeRepository.findById(trade.getId())).thenReturn(trade);
        doThrow(new IdorException("forbidden")).when(scenarioService)
                .validateUserOnIdorAndReturnScenario(userId, scenario.getId());

        assertThrows(IdorException.class, () -> service.updateHypotheticalTrade(
                new HypotheticalTradeToUpdateServiceDto(
                        userId, trade.getId(), "RU000A000002", 5, List.of())));

        assertEquals("RU000A000001", trade.getIsin());
        assertEquals(3, trade.getPositionSize());
        assertEquals(Scenario.ScenarioStatus.CALCULATED, scenario.getStatus());
        verify(hypotheticalTradeRepository, never()).persist(any(HypotheticalTrade.class));
        verifyNoInteractions(scenarioRepository);
    }

    @Test
    void deletesOwnedTrade() {
        UUID userId = UUID.randomUUID();
        Scenario scenario = scenario();
        HypotheticalTrade trade = trade(scenario, "RU000A000001", 3);
        when(hypotheticalTradeRepository.findById(trade.getId())).thenReturn(trade);

        service.deleteHypotheticalTrade(userId, trade.getId());

        verify(scenarioService).validateUserOnIdorAndReturnScenario(userId, scenario.getId());
        verify(hypotheticalTradeRepository).delete(trade);
    }

    @Test
    void doesNotDeleteMissingTrade() {
        UUID tradeId = UUID.randomUUID();

        assertThrows(EntityNotFoundException.class,
                () -> service.deleteHypotheticalTrade(UUID.randomUUID(), tradeId));

        verify(hypotheticalTradeRepository, never()).delete(any(HypotheticalTrade.class));
    }

    @Test
    void doesNotDeleteAnotherUsersTrade() {
        UUID userId = UUID.randomUUID();
        Scenario scenario = scenario();
        HypotheticalTrade trade = trade(scenario, "RU000A000001", 3);
        when(hypotheticalTradeRepository.findById(trade.getId())).thenReturn(trade);
        doThrow(new IdorException("forbidden")).when(scenarioService)
                .validateUserOnIdorAndReturnScenario(userId, scenario.getId());

        assertThrows(IdorException.class, () -> service.deleteHypotheticalTrade(userId, trade.getId()));

        verify(hypotheticalTradeRepository, never()).delete(any(HypotheticalTrade.class));
    }

    private static Scenario scenario() {
        return Scenario.builder()
                .id(UUID.randomUUID())
                .status(Scenario.ScenarioStatus.CALCULATED)
                .build();
    }

    private static HypotheticalTrade trade(Scenario scenario, String isin, int positionSize) {
        return HypotheticalTrade.builder()
                .id(UUID.randomUUID())
                .scenario(scenario)
                .isin(isin)
                .positionSize(positionSize)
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
