package team.anonyms.stockcalculator.riskmetricservice.service;

import io.quarkus.test.InjectMock;
import io.quarkus.test.component.QuarkusComponentTest;
import jakarta.inject.Inject;
import jakarta.persistence.EntityNotFoundException;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentMatchers;
import org.mockito.ArgumentCaptor;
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
import team.anonyms.stockcalculator.riskmetricservice.repository.ScenarioRepository;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@QuarkusComponentTest
class ScenarioServiceTest {
    @InjectMock
    ScenarioRepository scenarioRepository;

    @InjectMock
    HypotheticalTradeRepository hypotheticalTradeRepository;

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
        verifyNoInteractions(hypotheticalTradeRepository);
    }

    @Test
    void createsScenarioWithItsTrades() {
        UUID ownerId = UUID.randomUUID();
        ScenarioToCreateServiceDto request = new ScenarioToCreateServiceDto(ownerId, "portfolio", List.of(
                new HypotheticalTradeToCreateServiceDto("RU000A000001", 3, List.of(RiskMetric.Type.DV01)),
                new HypotheticalTradeToCreateServiceDto("RU000A000002", 5, List.of())
        ));
        AtomicReference<List<HypotheticalTrade>> savedTrades = new AtomicReference<>();
        doAnswer(invocation -> {
            Stream<HypotheticalTrade> trades = invocation.getArgument(0);
            savedTrades.set(trades.toList());
            return null;
        }).when(hypotheticalTradeRepository).persist(ArgumentMatchers.<Stream<HypotheticalTrade>>any());
        ArgumentCaptor<Scenario> scenarioCaptor = ArgumentCaptor.forClass(Scenario.class);

        service.createScenario(request);

        verify(scenarioRepository).persist(scenarioCaptor.capture());
        Scenario created = scenarioCaptor.getValue();
        assertEquals(ownerId, created.getOwnerId());
        assertEquals(List.of("RU000A000001", "RU000A000002"),
                savedTrades.get().stream().map(HypotheticalTrade::getIsin).toList());
        assertEquals(List.of(3, 5), savedTrades.get().stream().map(HypotheticalTrade::getPositionSize).toList());
        savedTrades.get().forEach(trade -> assertSame(created, trade.getScenario()));
    }

    @Test
    void rejectsDuplicateNameBeforeSaving() {
        UUID ownerId = UUID.randomUUID();
        ScenarioToCreateServiceDto request = new ScenarioToCreateServiceDto(ownerId, "portfolio", List.of());
        when(scenarioRepository.findScenarioByNameAndOwnerId("portfolio", ownerId))
                .thenReturn(Optional.of(scenario(ownerId)));

        assertThrows(EntityAlreadyExistsException.class, () -> service.createScenario(request));

        verify(scenarioRepository, never()).persist(any(Scenario.class));
        verifyNoInteractions(hypotheticalTradeRepository);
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
    void doesNotUpdateAnotherUsersScenario() {
        Scenario scenario = scenario(UUID.randomUUID());
        when(scenarioRepository.findById(scenario.getId())).thenReturn(scenario);

        assertThrows(IdorException.class, () -> service.updateScenario(
                new ScenarioToUpdateServiceDto(UUID.randomUUID(), scenario.getId(), "renamed")));

        assertEquals("portfolio", scenario.getName());
        verify(scenarioRepository, never()).persist(any(Scenario.class));
    }

    @Test
    void deletesOwnedScenario() {
        UUID ownerId = UUID.randomUUID();
        Scenario scenario = scenario(ownerId);
        when(scenarioRepository.findById(scenario.getId())).thenReturn(scenario);

        service.deleteScenario(ownerId, scenario.getId());

        verify(scenarioRepository).delete(scenario);
    }

    @Test
    void doesNotDeleteMissingScenario() {
        UUID scenarioId = UUID.randomUUID();

        assertThrows(EntityNotFoundException.class, () -> service.deleteScenario(UUID.randomUUID(), scenarioId));

        verify(scenarioRepository, never()).delete(any(Scenario.class));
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
