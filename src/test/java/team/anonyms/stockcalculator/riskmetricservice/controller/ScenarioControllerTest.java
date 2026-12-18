package team.anonyms.stockcalculator.riskmetricservice.controller;

import io.quarkus.test.InjectMock;
import io.quarkus.test.component.QuarkusComponentTest;
import jakarta.inject.Inject;
import jakarta.persistence.EntityNotFoundException;
import org.junit.jupiter.api.Test;
import team.anonyms.stockcalculator.riskmetricservice.dto.PaginationData;
import team.anonyms.stockcalculator.riskmetricservice.dto.controller.scenario.ScenarioControllerDto;
import team.anonyms.stockcalculator.riskmetricservice.dto.controller.scenario.ScenarioToCreateControllerDto;
import team.anonyms.stockcalculator.riskmetricservice.dto.controller.scenario.ScenarioToUpdateControllerDto;
import team.anonyms.stockcalculator.riskmetricservice.dto.service.scenario.ScenarioServiceDto;
import team.anonyms.stockcalculator.riskmetricservice.dto.service.scenario.ScenarioToCreateServiceDto;
import team.anonyms.stockcalculator.riskmetricservice.dto.service.scenario.ScenarioToUpdateServiceDto;
import team.anonyms.stockcalculator.riskmetricservice.entity.Scenario;
import team.anonyms.stockcalculator.riskmetricservice.exception.EntityAlreadyExistsException;
import team.anonyms.stockcalculator.riskmetricservice.exception.IdorException;
import team.anonyms.stockcalculator.riskmetricservice.mapper.ScenarioMapper;
import team.anonyms.stockcalculator.riskmetricservice.service.ScenarioService;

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
class ScenarioControllerTest {
    @InjectMock
    ScenarioService scenarioService;

    @InjectMock
    ScenarioMapper scenarioMapper;

    @Inject
    ScenarioController controller;

    @Test
    void returnsRequestedPageInServiceOrder() {
        UUID userId = UUID.randomUUID();
        ScenarioServiceDto first = new ScenarioServiceDto(
                UUID.randomUUID(), "first", Scenario.ScenarioStatus.CREATED, Instant.parse("2026-01-01T00:00:00Z"));
        ScenarioServiceDto second = new ScenarioServiceDto(
                UUID.randomUUID(), "second", Scenario.ScenarioStatus.CALCULATED, Instant.parse("2026-01-02T00:00:00Z"));
        ScenarioControllerDto firstDto = new ScenarioControllerDto(
                first.id(), first.name(), first.status(), first.updatedAt());
        ScenarioControllerDto secondDto = new ScenarioControllerDto(
                second.id(), second.name(), second.status(), second.updatedAt());
        when(scenarioService.getPaginatedScenarios(userId, new PaginationData(2, 3)))
                .thenReturn(List.of(first, second));
        when(scenarioMapper.scenarioServiceToControllerDto(first)).thenReturn(firstDto);
        when(scenarioMapper.scenarioServiceToControllerDto(second)).thenReturn(secondDto);

        assertEquals(List.of(firstDto, secondDto), controller.getPaginatedScenarios(userId, 2, 3));
        verify(scenarioService).getPaginatedScenarios(userId, new PaginationData(2, 3));
    }

    @Test
    void returnsEmptyPageWithoutMapping() {
        UUID userId = UUID.randomUUID();
        when(scenarioService.getPaginatedScenarios(userId, new PaginationData(0, 5)))
                .thenReturn(List.of());

        assertEquals(List.of(), controller.getPaginatedScenarios(userId, 0, 5));
        verifyNoInteractions(scenarioMapper);
    }

    @Test
    void createsScenarioUsingMappedBodyAndUserId() {
        UUID userId = UUID.randomUUID();
        ScenarioToCreateControllerDto request = new ScenarioToCreateControllerDto("portfolio", List.of());
        ScenarioToCreateServiceDto mapped = new ScenarioToCreateServiceDto(userId, "portfolio", List.of());
        when(scenarioMapper.scenarioToCreateControllerToServiceDto(userId, request)).thenReturn(mapped);

        controller.createScenario(userId, request);

        verify(scenarioMapper).scenarioToCreateControllerToServiceDto(userId, request);
        verify(scenarioService).createScenario(mapped);
    }

    @Test
    void propagatesDuplicateScenarioError() {
        UUID userId = UUID.randomUUID();
        ScenarioToCreateControllerDto request = new ScenarioToCreateControllerDto("portfolio", List.of());
        ScenarioToCreateServiceDto mapped = new ScenarioToCreateServiceDto(userId, "portfolio", List.of());
        EntityAlreadyExistsException failure = new EntityAlreadyExistsException("duplicate");
        when(scenarioMapper.scenarioToCreateControllerToServiceDto(userId, request)).thenReturn(mapped);
        doThrow(failure).when(scenarioService).createScenario(mapped);

        assertSame(failure, assertThrows(EntityAlreadyExistsException.class,
                () -> controller.createScenario(userId, request)));
    }

    @Test
    void updatesScenarioUsingMappedBodyAndUserId() {
        UUID userId = UUID.randomUUID();
        UUID scenarioId = UUID.randomUUID();
        ScenarioToUpdateControllerDto request = new ScenarioToUpdateControllerDto(scenarioId, "renamed");
        ScenarioToUpdateServiceDto mapped = new ScenarioToUpdateServiceDto(userId, scenarioId, "renamed");
        when(scenarioMapper.scenarioToUpdateControllerToServiceDto(userId, request)).thenReturn(mapped);

        controller.updateScenarios(userId, request);

        verify(scenarioService).updateScenario(mapped);
    }

    @Test
    void propagatesForbiddenScenarioUpdate() {
        UUID userId = UUID.randomUUID();
        UUID scenarioId = UUID.randomUUID();
        ScenarioToUpdateControllerDto request = new ScenarioToUpdateControllerDto(scenarioId, "renamed");
        ScenarioToUpdateServiceDto mapped = new ScenarioToUpdateServiceDto(userId, scenarioId, "renamed");
        IdorException failure = new IdorException("forbidden");
        when(scenarioMapper.scenarioToUpdateControllerToServiceDto(userId, request)).thenReturn(mapped);
        doThrow(failure).when(scenarioService).updateScenario(mapped);

        assertSame(failure, assertThrows(IdorException.class,
                () -> controller.updateScenarios(userId, request)));
    }

    @Test
    void deletesScenarioForRequestedUser() {
        UUID userId = UUID.randomUUID();
        UUID scenarioId = UUID.randomUUID();

        controller.deleteScenario(userId, scenarioId);

        verify(scenarioService).deleteScenario(userId, scenarioId);
        verifyNoInteractions(scenarioMapper);
    }

    @Test
    void propagatesMissingScenarioOnDelete() {
        UUID userId = UUID.randomUUID();
        UUID scenarioId = UUID.randomUUID();
        EntityNotFoundException failure = new EntityNotFoundException("missing scenario");
        doThrow(failure).when(scenarioService).deleteScenario(userId, scenarioId);

        assertSame(failure, assertThrows(EntityNotFoundException.class,
                () -> controller.deleteScenario(userId, scenarioId)));
    }
}
