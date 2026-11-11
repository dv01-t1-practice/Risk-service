package team.anonyms.stockcalculator.riskmetricservice.controller;

import io.quarkus.test.InjectMock;
import io.quarkus.test.component.QuarkusComponentTest;
import jakarta.inject.Inject;
import jakarta.persistence.EntityNotFoundException;
import org.junit.jupiter.api.Test;
import team.anonyms.stockcalculator.riskmetricservice.dto.controller.riskmetric.RiskMetricControllerDto;
import team.anonyms.stockcalculator.riskmetricservice.dto.service.riskmetric.RiskMetricServiceDto;
import team.anonyms.stockcalculator.riskmetricservice.entity.RiskMetric;
import team.anonyms.stockcalculator.riskmetricservice.exception.IdorException;
import team.anonyms.stockcalculator.riskmetricservice.mapper.RiskMetricMapper;
import team.anonyms.stockcalculator.riskmetricservice.service.RiskMetricService;

import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@QuarkusComponentTest
class RiskMetricControllerTest {
    @InjectMock
    RiskMetricService riskMetricService;

    @InjectMock
    RiskMetricMapper riskMetricMapper;

    @Inject
    RiskMetricController controller;

    @Test
    void updatesMetricsAndReturnsMappedResult() {
        UUID userId = UUID.randomUUID();
        UUID tradeId = UUID.randomUUID();
        List<RiskMetric.Type> request = List.of(RiskMetric.Type.DV01);
        List<RiskMetricServiceDto> serviceResult =
                List.of(new RiskMetricServiceDto(UUID.randomUUID(), RiskMetric.Type.DV01));
        List<RiskMetricControllerDto> controllerResult =
                List.of(new RiskMetricControllerDto(serviceResult.getFirst().id(), RiskMetric.Type.DV01));
        when(riskMetricService.updateRiskMetricsByHypotheticalTradeId(userId, tradeId, request))
                .thenReturn(serviceResult);
        when(riskMetricMapper.riskMetricListServiceToControllerDto(serviceResult))
                .thenReturn(controllerResult);

        assertSame(controllerResult, controller.updateRiskMetricsByHypotheticalTradeId(userId, tradeId, request));
        verify(riskMetricService).updateRiskMetricsByHypotheticalTradeId(userId, tradeId, request);
        verify(riskMetricMapper).riskMetricListServiceToControllerDto(serviceResult);
    }

    @Test
    void passesEmptyMetricSelectionToService() {
        UUID userId = UUID.randomUUID();
        UUID tradeId = UUID.randomUUID();
        List<RiskMetric.Type> request = List.of();
        List<RiskMetricServiceDto> serviceResult = List.of();
        List<RiskMetricControllerDto> controllerResult = List.of();
        when(riskMetricService.updateRiskMetricsByHypotheticalTradeId(userId, tradeId, request))
                .thenReturn(serviceResult);
        when(riskMetricMapper.riskMetricListServiceToControllerDto(serviceResult))
                .thenReturn(controllerResult);

        assertEquals(List.of(), controller.updateRiskMetricsByHypotheticalTradeId(userId, tradeId, request));
        verify(riskMetricService).updateRiskMetricsByHypotheticalTradeId(userId, tradeId, request);
    }

    @Test
    void rejectsAnotherUsersTradeBeforeMapping() {
        UUID userId = UUID.randomUUID();
        UUID tradeId = UUID.randomUUID();
        List<RiskMetric.Type> request = List.of(RiskMetric.Type.DV01);
        IdorException failure = new IdorException("forbidden");
        when(riskMetricService.updateRiskMetricsByHypotheticalTradeId(userId, tradeId, request))
                .thenThrow(failure);

        assertSame(failure, assertThrows(IdorException.class,
                () -> controller.updateRiskMetricsByHypotheticalTradeId(userId, tradeId, request)));
        verifyNoInteractions(riskMetricMapper);
    }

    @Test
    void propagatesMissingTradeBeforeMapping() {
        UUID userId = UUID.randomUUID();
        UUID tradeId = UUID.randomUUID();
        List<RiskMetric.Type> request = List.of(RiskMetric.Type.DV01);
        EntityNotFoundException failure = new EntityNotFoundException("missing trade");
        when(riskMetricService.updateRiskMetricsByHypotheticalTradeId(userId, tradeId, request))
                .thenThrow(failure);

        assertSame(failure, assertThrows(EntityNotFoundException.class,
                () -> controller.updateRiskMetricsByHypotheticalTradeId(userId, tradeId, request)));
        verifyNoInteractions(riskMetricMapper);
    }
}
