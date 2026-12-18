package team.anonyms.stockcalculator.riskmetricservice.service;

import io.quarkus.test.InjectMock;
import io.quarkus.test.component.QuarkusComponentTest;
import jakarta.inject.Inject;
import jakarta.persistence.EntityManager;
import jakarta.persistence.EntityNotFoundException;
import jakarta.persistence.LockModeType;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.InOrder;
import team.anonyms.stockcalculator.riskmetricservice.dto.PaginationData;
import team.anonyms.stockcalculator.riskmetricservice.dto.service.hypotheticaltrade.HypotheticalTradeToCreateServiceDto;
import team.anonyms.stockcalculator.riskmetricservice.dto.service.scenario.ScenarioServiceDto;
import team.anonyms.stockcalculator.riskmetricservice.dto.service.scenario.ScenarioToCreateServiceDto;
import team.anonyms.stockcalculator.riskmetricservice.dto.service.scenario.ScenarioToUpdateServiceDto;
import team.anonyms.stockcalculator.riskmetricservice.entity.HypotheticalTrade;
import team.anonyms.stockcalculator.riskmetricservice.entity.RiskMetric;
import team.anonyms.stockcalculator.riskmetricservice.entity.Scenario;
import team.anonyms.stockcalculator.riskmetricservice.exception.EntityAlreadyExistsException;
import team.anonyms.stockcalculator.riskmetricservice.exception.IdorException;
import team.anonyms.stockcalculator.riskmetricservice.repository.HypotheticalTradeRepository;
import team.anonyms.stockcalculator.riskmetricservice.repository.RiskMetricRepository;
import team.anonyms.stockcalculator.riskmetricservice.repository.ScenarioRepository;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@QuarkusComponentTest
class ScenarioServiceTest {
    @InjectMock
    ScenarioRepository scenarioRepository;

    @InjectMock
    HypotheticalTradeRepository hypotheticalTradeRepository;

    @InjectMock
    RiskMetricRepository riskMetricRepository;

    @Inject
    ScenarioService service;

    @Test
    void returnsScenarioToItsOwner() {
        UUID ownerId = UUID.randomUUID();
        Scenario scenario = scenario(ownerId);
        when(scenarioRepository.findById(scenario.getId())).thenReturn(scenario);

        assertSame(scenario, service.validateUserOnIdorAndReturnScenario(ownerId, scenario.getId()));
    }

    @Test
    void rejectsMissingScenario() {
        UUID scenarioId = UUID.randomUUID();

        EntityNotFoundException failure = assertThrows(EntityNotFoundException.class,
                () -> service.validateUserOnIdorAndReturnScenario(UUID.randomUUID(), scenarioId));

        assertEquals("Scenario is not found; id=" + scenarioId, failure.getMessage());
    }

    @Test
    void rejectsAnotherUsersScenario() {
        Scenario scenario = scenario(UUID.randomUUID());
        when(scenarioRepository.findById(scenario.getId())).thenReturn(scenario);

        assertThrows(IdorException.class,
                () -> service.validateUserOnIdorAndReturnScenario(UUID.randomUUID(), scenario.getId()));
    }

    @Test
    void validatesOwnerOfAlreadyLoadedScenario() {
        UUID ownerId = UUID.randomUUID();
        Scenario scenario = scenario(ownerId);

        service.validateUserOnIdor(ownerId, scenario);
        assertThrows(IdorException.class, () -> service.validateUserOnIdor(UUID.randomUUID(), scenario));
    }

    @Test
    void locksScenarioForChangesOfStatusesOfItsTrades() {
        Scenario scenario = scenario(UUID.randomUUID());
        when(scenarioRepository.findById(scenario.getId(), LockModeType.PESSIMISTIC_WRITE)).thenReturn(scenario);

        assertSame(scenario, service.lockScenario(scenario.getId()));
    }

    @Test
    void doesNotLockMissingScenario() {
        UUID scenarioId = UUID.randomUUID();

        assertThrows(EntityNotFoundException.class, () -> service.lockScenario(scenarioId));
    }

    @Test
    void refreshesStatusByCalculationStatusesOfTrades() {
        Scenario scenario = scenario(UUID.randomUUID());
        when(hypotheticalTradeRepository.countByCalculationStatus(scenario)).thenReturn(Map.of(
                HypotheticalTrade.CalculationStatus.CALCULATED, 1L,
                HypotheticalTrade.CalculationStatus.PARSING, 1L
        ));

        service.refreshStatus(scenario);

        assertEquals(Scenario.ScenarioStatus.PARSING, scenario.getStatus());
    }

    @Test
    void mapsRequestedPageOfScenarios() {
        UUID ownerId = UUID.randomUUID();
        Scenario first = scenario(ownerId);
        Scenario second = scenario(ownerId);
        when(scenarioRepository.findPaginatedScenariosByOwnerId(ownerId, 2, 3))
                .thenReturn(List.of(first, second));

        List<ScenarioServiceDto> result = service.getPaginatedScenarios(ownerId, new PaginationData(2, 3));

        assertEquals(List.of(
                new ScenarioServiceDto(first.getId(), first.getName(), first.getStatus(), first.getUpdatedAt()),
                new ScenarioServiceDto(second.getId(), second.getName(), second.getStatus(), second.getUpdatedAt())
        ), result);
    }

    @Test
    void createsScenarioWithoutTrades() {
        UUID ownerId = UUID.randomUUID();
        ScenarioToCreateServiceDto request = new ScenarioToCreateServiceDto(ownerId, "portfolio", null);
        ArgumentCaptor<Scenario> captor = ArgumentCaptor.forClass(Scenario.class);

        service.createScenario(request);

        verify(scenarioRepository).persist(captor.capture());
        Scenario created = captor.getValue();
        assertEquals(ownerId, created.getOwnerId());
        assertEquals("portfolio", created.getName());
        assertEquals(Scenario.ScenarioStatus.CREATED, created.getStatus());
        verifyNoInteractions(hypotheticalTradeRepository, riskMetricRepository);
    }

    @Test
    void createsScenarioWithItsTradesAndTheirRiskMetrics() {
        UUID ownerId = UUID.randomUUID();
        ScenarioToCreateServiceDto request = new ScenarioToCreateServiceDto(ownerId, "portfolio", List.of(
                new HypotheticalTradeToCreateServiceDto("RU000A1038V6", 3, List.of(RiskMetric.Type.DV01)),
                new HypotheticalTradeToCreateServiceDto("SU26238RMFS4", 5, List.of())
        ));
        ArgumentCaptor<Scenario> scenarioCaptor = ArgumentCaptor.forClass(Scenario.class);
        ArgumentCaptor<HypotheticalTrade> tradeCaptor = ArgumentCaptor.forClass(HypotheticalTrade.class);

        service.createScenario(request);

        verify(scenarioRepository).persist(scenarioCaptor.capture());
        verify(hypotheticalTradeRepository, times(2)).persist(tradeCaptor.capture());
        Scenario created = scenarioCaptor.getValue();
        List<HypotheticalTrade> savedTrades = tradeCaptor.getAllValues();
        assertEquals(ownerId, created.getOwnerId());
        assertEquals(List.of("RU000A1038V6", "SU26238RMFS4"),
                savedTrades.stream().map(HypotheticalTrade::getIsin).toList());
        assertEquals(List.of(3, 5), savedTrades.stream().map(HypotheticalTrade::getPositionSize).toList());
        savedTrades.forEach(trade -> {
            assertSame(created, trade.getScenario());
            assertEquals(HypotheticalTrade.CalculationStatus.CREATED, trade.getCalculationStatus());
        });
        verify(riskMetricRepository).persist(List.of(RiskMetric.Type.DV01), savedTrades.get(0));
        verify(riskMetricRepository).persist(List.of(), savedTrades.get(1));
    }

    @Test
    void rejectsDuplicateNameBeforeSaving() {
        UUID ownerId = UUID.randomUUID();
        ScenarioToCreateServiceDto request = new ScenarioToCreateServiceDto(ownerId, "portfolio", List.of());
        when(scenarioRepository.findScenarioByNameAndOwnerId("portfolio", ownerId))
                .thenReturn(Optional.of(scenario(ownerId)));

        assertThrows(EntityAlreadyExistsException.class, () -> service.createScenario(request));

        verify(scenarioRepository, never()).persist(any(Scenario.class));
        verifyNoInteractions(hypotheticalTradeRepository, riskMetricRepository);
    }

    @Test
    void updatesOwnedScenario() {
        UUID ownerId = UUID.randomUUID();
        Scenario scenario = scenario(ownerId);
        when(scenarioRepository.findById(scenario.getId())).thenReturn(scenario);

        service.updateScenario(new ScenarioToUpdateServiceDto(ownerId, scenario.getId(), "renamed"));

        assertEquals("renamed", scenario.getName());
        verify(scenarioRepository).persist(scenario);
    }

    @Test
    void keepsNameOfScenarioIfItIsSentAgain() {
        UUID ownerId = UUID.randomUUID();
        Scenario scenario = scenario(ownerId);
        when(scenarioRepository.findById(scenario.getId())).thenReturn(scenario);
        when(scenarioRepository.findScenarioByNameAndOwnerId("portfolio", ownerId)).thenReturn(Optional.of(scenario));

        service.updateScenario(new ScenarioToUpdateServiceDto(ownerId, scenario.getId(), "portfolio"));

        assertEquals("portfolio", scenario.getName());
        verify(scenarioRepository).persist(scenario);
    }

    @Test
    void rejectsNameOfAnotherScenarioOfTheOwner() {
        UUID ownerId = UUID.randomUUID();
        Scenario scenario = scenario(ownerId);
        when(scenarioRepository.findById(scenario.getId())).thenReturn(scenario);
        when(scenarioRepository.findScenarioByNameAndOwnerId("taken", ownerId))
                .thenReturn(Optional.of(scenario(ownerId)));

        assertThrows(EntityAlreadyExistsException.class, () -> service.updateScenario(
                new ScenarioToUpdateServiceDto(ownerId, scenario.getId(), "taken")));

        assertEquals("portfolio", scenario.getName());
        verify(scenarioRepository, never()).persist(any(Scenario.class));
    }

    @Test
    void doesNotUpdateAnotherUsersScenario() {
        Scenario scenario = scenario(UUID.randomUUID());
        when(scenarioRepository.findById(scenario.getId())).thenReturn(scenario);

        assertThrows(IdorException.class, () -> service.updateScenario(
                new ScenarioToUpdateServiceDto(UUID.randomUUID(), scenario.getId(), "renamed")));

        assertEquals("portfolio", scenario.getName());
        verify(scenarioRepository, never()).persist(any(Scenario.class));
    }

    @Test
    void deletesOwnedScenarioAfterItsTradesAndTheirRiskMetrics() {
        UUID ownerId = UUID.randomUUID();
        Scenario scenario = scenario(ownerId);
        HypotheticalTrade trade = HypotheticalTrade.builder()
                .id(UUID.randomUUID())
                .scenario(scenario)
                .isin("RU000A1038V6")
                .positionSize(3)
                .build();
        EntityManager entityManager = mock(EntityManager.class);
        when(scenarioRepository.findById(scenario.getId())).thenReturn(scenario);
        when(scenarioRepository.getEntityManager()).thenReturn(entityManager);
        when(hypotheticalTradeRepository.findAllHypotheticalTradesByScenario(scenario)).thenReturn(List.of(trade));

        service.deleteScenario(ownerId, scenario.getId());

        // Trades and risk metrics reference the scenario, so they are deleted first, under the lock of the scenario
        InOrder inOrder = inOrder(entityManager, riskMetricRepository, hypotheticalTradeRepository, scenarioRepository);
        inOrder.verify(entityManager).refresh(scenario, LockModeType.PESSIMISTIC_WRITE);
        inOrder.verify(riskMetricRepository).deleteAllByHypotheticalTrade(trade);
        inOrder.verify(hypotheticalTradeRepository).delete(trade);
        inOrder.verify(scenarioRepository).delete(scenario);
    }

    @Test
    void doesNotDeleteMissingScenario() {
        UUID scenarioId = UUID.randomUUID();

        assertThrows(EntityNotFoundException.class, () -> service.deleteScenario(UUID.randomUUID(), scenarioId));

        verify(scenarioRepository, never()).delete(any(Scenario.class));
        verifyNoInteractions(hypotheticalTradeRepository, riskMetricRepository);
    }

    private static Scenario scenario(UUID ownerId) {
        return Scenario.builder()
                .id(UUID.randomUUID())
                .ownerId(ownerId)
                .name("portfolio")
                .status(Scenario.ScenarioStatus.CALCULATED)
                .updatedAt(Instant.parse("2026-01-01T00:00:00Z"))
                .build();
    }
}
