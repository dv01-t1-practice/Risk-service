package team.anonyms.stockcalculator.riskmetricservice.controller;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.quarkus.test.InjectMock;
import io.quarkus.test.common.http.TestHTTPResource;
import io.quarkus.test.junit.QuarkusTest;
import io.quarkus.test.junit.TestProfile;
import jakarta.inject.Inject;
import jakarta.persistence.EntityNotFoundException;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import team.anonyms.stockcalculator.riskmetricservice.dto.PaginationData;
import team.anonyms.stockcalculator.riskmetricservice.dto.service.hypotheticaltrade.HypotheticalTradeServiceDto;
import team.anonyms.stockcalculator.riskmetricservice.dto.service.riskmetric.RiskMetricServiceDto;
import team.anonyms.stockcalculator.riskmetricservice.dto.service.scenario.ScenarioResultServiceDto;
import team.anonyms.stockcalculator.riskmetricservice.dto.service.scenario.ScenarioServiceDto;
import team.anonyms.stockcalculator.riskmetricservice.dto.service.scenario.ScenarioToCreateServiceDto;
import team.anonyms.stockcalculator.riskmetricservice.dto.service.scenario.ScenarioToUpdateServiceDto;
import team.anonyms.stockcalculator.riskmetricservice.entity.RiskMetric;
import team.anonyms.stockcalculator.riskmetricservice.entity.Scenario;
import team.anonyms.stockcalculator.riskmetricservice.exception.EntityAlreadyExistsException;
import team.anonyms.stockcalculator.riskmetricservice.exception.IdorException;
import team.anonyms.stockcalculator.riskmetricservice.service.HypotheticalTradeService;
import team.anonyms.stockcalculator.riskmetricservice.service.RiskMetricService;
import team.anonyms.stockcalculator.riskmetricservice.service.ScenarioService;
import team.anonyms.stockcalculator.riskmetricservice.service.kafka.KafkaProducerService;
import team.anonyms.stockcalculator.riskmetricservice.support.DatabaseTestProfile;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@QuarkusTest
@TestProfile(DatabaseTestProfile.class)
class HttpContractIntegrationTest {
    @TestHTTPResource("/") URI baseUri;
    @Inject ObjectMapper objectMapper;
    @InjectMock ScenarioService scenarioService;
    @InjectMock HypotheticalTradeService tradeService;
    @InjectMock RiskMetricService riskMetricService;
    @InjectMock KafkaProducerService kafkaProducerService;

    private final HttpClient client = HttpClient.newHttpClient();

    @Test
    void scenarioListUsesHeaderAndPaginationAndReturnsJson() throws Exception {
        UUID userId = UUID.randomUUID();
        UUID scenarioId = UUID.randomUUID();
        when(scenarioService.getPaginatedScenarios(userId, new PaginationData(2, 3)))
                .thenReturn(List.of(new ScenarioServiceDto(
                        scenarioId, "Bonds", Scenario.ScenarioStatus.CREATED, Instant.parse("2026-01-01T00:00:00Z"))));

        HttpResponse<String> response = request("GET", "scenario?page=2&size=3", userId, null);

        assertEquals(200, response.statusCode());
        JsonNode body = objectMapper.readTree(response.body());
        assertEquals(1, body.size());
        assertEquals(scenarioId.toString(), body.get(0).get("id").asText());
        assertEquals("Bonds", body.get(0).get("name").asText());
        assertEquals("CREATED", body.get(0).get("status").asText());
        verify(scenarioService).getPaginatedScenarios(userId, new PaginationData(2, 3));
    }

    @Test
    void scenarioListUsesDefaultPageAndSize() throws Exception {
        UUID userId = UUID.randomUUID();
        when(scenarioService.getPaginatedScenarios(userId, new PaginationData(0, 5))).thenReturn(List.of());

        HttpResponse<String> response = request("GET", "scenario", userId, null);

        assertEquals(200, response.statusCode());
        assertTrue(objectMapper.readTree(response.body()).isArray());
        verify(scenarioService).getPaginatedScenarios(userId, new PaginationData(0, 5));
    }

    @Test
    void scenarioCreateUpdateAndDeleteBindJsonAndReturnDeclaredStatuses() throws Exception {
        UUID userId = UUID.randomUUID();
        UUID scenarioId = UUID.randomUUID();

        assertEquals(201, request("POST", "scenario", userId,
                "{\"name\":\"Bonds\",\"hypotheticalTrades\":[]}").statusCode());
        ArgumentCaptor<ScenarioToCreateServiceDto> created = ArgumentCaptor.forClass(ScenarioToCreateServiceDto.class);
        verify(scenarioService).createScenario(created.capture());
        assertEquals(userId, created.getValue().ownerId());
        assertEquals("Bonds", created.getValue().name());
        assertTrue(created.getValue().hypotheticalTrades().isEmpty());

        assertEquals(200, request("PUT", "scenario", userId,
                "{\"scenarioId\":\"" + scenarioId + "\",\"name\":\"Renamed\"}").statusCode());
        ArgumentCaptor<ScenarioToUpdateServiceDto> updated = ArgumentCaptor.forClass(ScenarioToUpdateServiceDto.class);
        verify(scenarioService).updateScenario(updated.capture());
        assertEquals(userId, updated.getValue().ownerId());
        assertEquals(scenarioId, updated.getValue().scenarioId());
        assertEquals("Renamed", updated.getValue().name());

        assertEquals(204, request("DELETE", "scenario?scenarioId=" + scenarioId, userId, null).statusCode());
        verify(scenarioService).deleteScenario(userId, scenarioId);
    }

    @Test
    void tradeEndpointsBindScenarioAndTradeIds() throws Exception {
        UUID userId = UUID.randomUUID();
        UUID scenarioId = UUID.randomUUID();
        UUID tradeId = UUID.randomUUID();
        when(tradeService.getAllHypotheticalTradesByScenarioId(userId, scenarioId))
                .thenReturn(List.of(new HypotheticalTradeServiceDto(tradeId, "RU000A", 12,
                        List.of(RiskMetric.Type.DV01))));

        HttpResponse<String> listed = request("GET", "hypothetical-trade?scenarioId=" + scenarioId, userId, null);
        assertEquals(200, listed.statusCode());
        JsonNode trade = objectMapper.readTree(listed.body()).get(0);
        assertEquals(tradeId.toString(), trade.get("id").asText());
        assertEquals("RU000A", trade.get("isin").asText());
        assertEquals("DV01", trade.get("type").get(0).asText());

        assertEquals(201, request("POST", "hypothetical-trade?scenarioId=" + scenarioId, userId,
                "{\"isin\":\"RU000A\",\"positionSize\":12,\"riskMetrics\":[\"DV01\"]}").statusCode());
        verify(tradeService).createHypotheticalTrade(org.mockito.ArgumentMatchers.eq(userId),
                org.mockito.ArgumentMatchers.eq(scenarioId), any());

        assertEquals(200, request("PUT", "hypothetical-trade", userId,
                "{\"hypotheticalTradeId\":\"" + tradeId
                        + "\",\"isin\":\"RU000B\",\"positionSize\":15,\"riskMetrics\":[\"DV01\"]}")
                .statusCode());
        verify(tradeService).updateHypotheticalTrade(any());

        assertEquals(204, request("DELETE", "hypothetical-trade?hypotheticalTradeId=" + tradeId,
                userId, null).statusCode());
        verify(tradeService).deleteHypotheticalTrade(userId, tradeId);
    }

    @Test
    void riskMetricUpdateBindsJsonListAndReturnsMappedResponse() throws Exception {
        UUID userId = UUID.randomUUID();
        UUID tradeId = UUID.randomUUID();
        UUID metricId = UUID.randomUUID();
        when(riskMetricService.updateRiskMetricsByHypotheticalTradeId(userId, tradeId,
                List.of(RiskMetric.Type.DV01)))
                .thenReturn(List.of(new RiskMetricServiceDto(metricId, RiskMetric.Type.DV01)));

        HttpResponse<String> response = request("PUT", "risk-metric?hypotheticalTradeId=" + tradeId,
                userId, "[\"DV01\"]");

        assertEquals(200, response.statusCode());
        JsonNode metric = objectMapper.readTree(response.body()).get(0);
        assertEquals(metricId.toString(), metric.get("id").asText());
        assertEquals("DV01", metric.get("riskMetric").asText());
        verify(riskMetricService).updateRiskMetricsByHypotheticalTradeId(userId, tradeId,
                List.of(RiskMetric.Type.DV01));
    }

    @Test
    void calculatorEndpointsBindPathAndBodyAndReturnDeclaredStatuses() throws Exception {
        UUID userId = UUID.randomUUID();
        UUID scenarioId = UUID.randomUUID();
        UUID tradeId = UUID.randomUUID();
        when(riskMetricService.getAllResultsByScenarioId(userId, scenarioId))
                .thenReturn(new ScenarioResultServiceDto(scenarioId, List.of()));
        when(riskMetricService.getAllResultsByHypotheticalTradeId(userId, tradeId)).thenReturn(List.of());

        HttpResponse<String> scenarioResult = request("GET",
                "calculator/result/risk-metric/scenario/" + scenarioId, userId, null);
        assertEquals(200, scenarioResult.statusCode());
        assertEquals(scenarioId.toString(),
                objectMapper.readTree(scenarioResult.body()).get("scenarioId").asText());

        HttpResponse<String> tradeResult = request("GET",
                "calculator/result/risk-metric/hypothetical-trade/" + tradeId, userId, null);
        assertEquals(200, tradeResult.statusCode());
        assertTrue(objectMapper.readTree(tradeResult.body()).isArray());

        assertEquals(202, request("POST", "calculator/hypothetical-trade", userId,
                "\"" + tradeId + "\"").statusCode());
        verify(kafkaProducerService).calculateRiskMetricForHypotheticalTrade(userId, tradeId);
        assertEquals(202, request("POST", "calculator/scenario", userId,
                "\"" + scenarioId + "\"").statusCode());
        verify(kafkaProducerService).calculateRiskMetricForScenario(userId, scenarioId);
    }

    @Test
    void exceptionMappersReturn404409And403WithErrorBody() throws Exception {
        UUID userId = UUID.randomUUID();
        UUID scenarioId = UUID.randomUUID();
        when(scenarioService.getPaginatedScenarios(userId, new PaginationData(0, 5)))
                .thenThrow(new EntityNotFoundException("scenario missing"));
        HttpResponse<String> missing = request("GET", "scenario", userId, null);
        assertError(missing, 404, "scenario missing");

        doThrow(new EntityAlreadyExistsException("duplicate scenario"))
                .when(scenarioService).createScenario(any());
        HttpResponse<String> duplicate = request("POST", "scenario", userId,
                "{\"name\":\"Bonds\",\"hypotheticalTrades\":[]}");
        assertError(duplicate, 409, "duplicate scenario");

        doThrow(new IdorException("access denied"))
                .when(scenarioService).deleteScenario(userId, scenarioId);
        HttpResponse<String> denied = request("DELETE", "scenario?scenarioId=" + scenarioId, userId, null);
        assertError(denied, 403, "access denied");
    }

    private HttpResponse<String> request(String method, String path, UUID userId, String json) throws Exception {
        HttpRequest.Builder builder = HttpRequest.newBuilder(baseUri.resolve("api/v1/" + path))
                .header("X-User-Id", userId.toString());
        if (json != null) {
            builder.header("Content-Type", "application/json");
        }
        builder.method(method, json == null ? HttpRequest.BodyPublishers.noBody()
                : HttpRequest.BodyPublishers.ofString(json));
        return client.send(builder.build(), HttpResponse.BodyHandlers.ofString());
    }

    private void assertError(HttpResponse<String> response, int status, String message) throws Exception {
        assertEquals(status, response.statusCode());
        JsonNode body = objectMapper.readTree(response.body());
        assertEquals(message, body.get("errorMessage").asText());
        assertTrue(body.get("probableSolution").asText().length() > 0);
    }
}
