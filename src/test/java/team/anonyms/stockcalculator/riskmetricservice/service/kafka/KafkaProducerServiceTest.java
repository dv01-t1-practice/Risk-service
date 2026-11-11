package team.anonyms.stockcalculator.riskmetricservice.service.kafka;

import io.quarkus.test.InjectMock;
import io.quarkus.test.component.QuarkusComponentTest;
import jakarta.inject.Inject;
import jakarta.persistence.EntityNotFoundException;
import org.eclipse.microprofile.reactive.messaging.Channel;
import org.eclipse.microprofile.reactive.messaging.Emitter;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import team.anonyms.stockcalculator.riskmetricservice.dto.service.hypotheticaltrade.HypotheticalTradeServiceDto;
import team.anonyms.stockcalculator.riskmetricservice.dto.service.kafka.ParsingRequest;
import team.anonyms.stockcalculator.riskmetricservice.entity.HypotheticalTrade;
import team.anonyms.stockcalculator.riskmetricservice.entity.RiskMetric;
import team.anonyms.stockcalculator.riskmetricservice.entity.Scenario;
import team.anonyms.stockcalculator.riskmetricservice.exception.IdorException;
import team.anonyms.stockcalculator.riskmetricservice.repository.HypotheticalTradeRepository;
import team.anonyms.stockcalculator.riskmetricservice.repository.RiskMetricRepository;
import team.anonyms.stockcalculator.riskmetricservice.service.HypotheticalTradeService;
import team.anonyms.stockcalculator.riskmetricservice.service.ScenarioService;

import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@QuarkusComponentTest
class KafkaProducerServiceTest {
    @InjectMock
    ScenarioService scenarioService;

    @InjectMock
    HypotheticalTradeService hypotheticalTradeService;

    @InjectMock
    HypotheticalTradeRepository tradeRepository;

    @InjectMock
    RiskMetricRepository riskMetricRepository;

    @InjectMock
    @Channel("parsing-requests")
    Emitter<ParsingRequest> emitter;

    @Inject
    KafkaProducerService service;

    @Test
    void sendsParsingRequestForOwnedTrade() {
        UUID userId = UUID.randomUUID();
        Scenario scenario = scenario();
        HypotheticalTrade trade = trade(scenario, "RU000A000001");
        when(tradeRepository.findById(trade.getId())).thenReturn(trade);
        when(scenarioService.validateUserOnIdorAndReturnScenario(userId, scenario.getId())).thenReturn(scenario);
        when(riskMetricRepository.findAllRiskMetricsByHypotheticalTrade(trade)).thenReturn(List.of(metric(trade)));
        ArgumentCaptor<ParsingRequest> requestCaptor = ArgumentCaptor.forClass(ParsingRequest.class);

        service.calculateRiskMetricForHypotheticalTrade(userId, trade.getId());

        verify(scenarioService).validateUserOnIdorAndReturnScenario(userId, scenario.getId());
        verify(emitter).send(requestCaptor.capture());
        assertEquals(new ParsingRequest(scenario.getId(), trade.getIsin(), List.of(RiskMetric.Type.DV01)),
                requestCaptor.getValue());
    }

    @Test
    void doesNotSendRequestForMissingTrade() {
        UUID userId = UUID.randomUUID();
        UUID tradeId = UUID.randomUUID();

        assertThrows(EntityNotFoundException.class,
                () -> service.calculateRiskMetricForHypotheticalTrade(userId, tradeId));

        verifyNoInteractions(scenarioService, riskMetricRepository, emitter);
    }

    @Test
    void doesNotSendRequestForAnotherUsersTrade() {
        UUID userId = UUID.randomUUID();
        Scenario scenario = scenario();
        HypotheticalTrade trade = trade(scenario, "RU000A000001");
        when(tradeRepository.findById(trade.getId())).thenReturn(trade);
        doThrow(new IdorException("forbidden")).when(scenarioService)
                .validateUserOnIdorAndReturnScenario(userId, scenario.getId());

        assertThrows(IdorException.class,
                () -> service.calculateRiskMetricForHypotheticalTrade(userId, trade.getId()));

        verifyNoInteractions(riskMetricRepository, emitter);
    }

    @Test
    void sendsOneRequestPerScenarioTradeInOrder() {
        UUID userId = UUID.randomUUID();
        Scenario scenario = scenario();
        HypotheticalTrade first = trade(scenario, "RU000A000001");
        HypotheticalTrade second = trade(scenario, "RU000A000002");
        when(hypotheticalTradeService.getAllHypotheticalTradesByScenarioId(userId, scenario.getId()))
                .thenReturn(List.of(
                        new HypotheticalTradeServiceDto(first.getId(), first.getIsin(), 3,
                                List.of(RiskMetric.Type.DV01)),
                        new HypotheticalTradeServiceDto(second.getId(), second.getIsin(), 3,
                                List.of(RiskMetric.Type.DV01))
                ));
        when(tradeRepository.findById(first.getId())).thenReturn(first);
        when(tradeRepository.findById(second.getId())).thenReturn(second);
        when(riskMetricRepository.findAllRiskMetricsByHypotheticalTrade(first)).thenReturn(List.of(metric(first)));
        when(riskMetricRepository.findAllRiskMetricsByHypotheticalTrade(second)).thenReturn(List.of(metric(second)));
        ArgumentCaptor<ParsingRequest> requestCaptor = ArgumentCaptor.forClass(ParsingRequest.class);

        service.calculateRiskMetricForScenario(userId, scenario.getId());

        verify(emitter, org.mockito.Mockito.times(2)).send(requestCaptor.capture());
        assertEquals(List.of(
                new ParsingRequest(scenario.getId(), first.getIsin(), List.of(RiskMetric.Type.DV01)),
                new ParsingRequest(scenario.getId(), second.getIsin(), List.of(RiskMetric.Type.DV01))
        ), requestCaptor.getAllValues());
    }

    @Test
    void sendsNothingForEmptyScenario() {
        UUID userId = UUID.randomUUID();
        Scenario scenario = scenario();
        when(hypotheticalTradeService.getAllHypotheticalTradesByScenarioId(userId, scenario.getId()))
                .thenReturn(List.of());

        service.calculateRiskMetricForScenario(userId, scenario.getId());

        verify(scenarioService).validateUserOnIdorAndReturnScenario(userId, scenario.getId());
        verifyNoInteractions(tradeRepository, riskMetricRepository, emitter);
    }

    @Test
    void doesNotSendRequestsForAnotherUsersScenario() {
        UUID userId = UUID.randomUUID();
        UUID scenarioId = UUID.randomUUID();
        doThrow(new IdorException("forbidden")).when(scenarioService)
                .validateUserOnIdorAndReturnScenario(userId, scenarioId);

        assertThrows(IdorException.class,
                () -> service.calculateRiskMetricForScenario(userId, scenarioId));

        verifyNoInteractions(hypotheticalTradeService, tradeRepository, riskMetricRepository, emitter);
    }

    private static Scenario scenario() {
        return Scenario.builder().id(UUID.randomUUID()).build();
    }

    private static HypotheticalTrade trade(Scenario scenario, String isin) {
        return HypotheticalTrade.builder()
                .id(UUID.randomUUID())
                .scenario(scenario)
                .isin(isin)
                .positionSize(3)
                .build();
    }

    private static RiskMetric metric(HypotheticalTrade trade) {
        return RiskMetric.builder()
                .hypotheticalTrade(trade)
                .type(RiskMetric.Type.DV01)
                .build();
    }
}
