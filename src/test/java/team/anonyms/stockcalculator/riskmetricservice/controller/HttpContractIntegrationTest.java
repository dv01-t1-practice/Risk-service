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
import team.anonyms.stockcalculator.riskmetricservice.dto.service.hypotheticaltrade.HypotheticalTradeToCreateServiceDto;
import team.anonyms.stockcalculator.riskmetricservice.dto.service.hypotheticaltrade.HypotheticalTradeToUpdateServiceDto;
import team.anonyms.stockcalculator.riskmetricservice.dto.service.riskmetric.RiskMetricServiceDto;
import team.anonyms.stockcalculator.riskmetricservice.dto.service.scenario.ScenarioResultServiceDto;
import team.anonyms.stockcalculator.riskmetricservice.dto.service.scenario.ScenarioServiceDto;
import team.anonyms.stockcalculator.riskmetricservice.dto.service.scenario.ScenarioToCreateServiceDto;
import team.anonyms.stockcalculator.riskmetricservice.dto.service.scenario.ScenarioToUpdateServiceDto;
import team.anonyms.stockcalculator.riskmetricservice.entity.HypotheticalTrade;
import team.anonyms.stockcalculator.riskmetricservice.entity.RiskMetric;
import team.anonyms.stockcalculator.riskmetricservice.entity.Scenario;
import team.anonyms.stockcalculator.riskmetricservice.exception.EntityAlreadyExistsException;
import team.anonyms.stockcalculator.riskmetricservice.exception.IdorException;
import team.anonyms.stockcalculator.riskmetricservice.service.HypotheticalTradeService;
import team.anonyms.stockcalculator.riskmetricservice.service.RiskMetricCalculationService;
import team.anonyms.stockcalculator.riskmetricservice.service.RiskMetricService;
import team.anonyms.stockcalculator.riskmetricservice.service.ScenarioService;
import team.anonyms.stockcalculator.riskmetricservice.support.DatabaseTestProfile;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/**
 * Binding of requests and statuses and bodies of responses; the services are mocked
 */
@QuarkusTest
@TestProfile(DatabaseTestProfile.class)
class HttpContractIntegrationTest {
    @TestHTTPResource("/") URI baseUri;
    @Inject ObjectMapper objectMapper;
    @InjectMock ScenarioService scenarioService;
    @InjectMock HypotheticalTradeService tradeService;
    @InjectMock RiskMetricService riskMetricService;
    @InjectMock RiskMetricCalculationService riskMetricCalculationService;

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
                "{\"name\":\" Bonds \",\"hypotheticalTrades\":[]}").statusCode());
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
                .thenReturn(List.of(new HypotheticalTradeServiceDto(tradeId, "RU000A1038V6", 12,
                        List.of(RiskMetric.Type.DV01), HypotheticalTrade.CalculationStatus.FAILED,
                        "Instrument is not found on MOEX")));

        HttpResponse<String> listed = request("GET", "hypothetical-trade?scenarioId=" + scenarioId, userId, null);
        assertEquals(200, listed.statusCode());
        JsonNode trade = objectMapper.readTree(listed.body()).get(0);
        assertEquals(tradeId.toString(), trade.get("id").asText());
        assertEquals("RU000A1038V6", trade.get("isin").asText());
        assertEquals("DV01", trade.get("type").get(0).asText());
        assertEquals("FAILED", trade.get("calculationStatus").asText());
        assertEquals("Instrument is not found on MOEX", trade.get("calculationError").asText());

        assertEquals(201, request("POST", "hypothetical-trade?scenarioId=" + scenarioId, userId,
                "{\"isin\":\" ru000a1038v6 \",\"positionSize\":12,\"riskMetrics\":[\"DV01\"]}").statusCode());
        ArgumentCaptor<HypotheticalTradeToCreateServiceDto> created =
                ArgumentCaptor.forClass(HypotheticalTradeToCreateServiceDto.class);
        verify(tradeService).createHypotheticalTrade(eq(userId), eq(scenarioId), created.capture());
        assertEquals(
                new HypotheticalTradeToCreateServiceDto("RU000A1038V6", 12, List.of(RiskMetric.Type.DV01)),
                created.getValue()
        );

        assertEquals(200, request("PUT", "hypothetical-trade", userId,
                "{\"hypotheticalTradeId\":\"" + tradeId
                        + "\",\"isin\":\"SU26238RMFS4\",\"positionSize\":15,\"riskMetrics\":[\"DV01\"]}")
                .statusCode());
        ArgumentCaptor<HypotheticalTradeToUpdateServiceDto> updated =
                ArgumentCaptor.forClass(HypotheticalTradeToUpdateServiceDto.class);
        verify(tradeService).updateHypotheticalTrade(updated.capture());
        assertEquals(userId, updated.getValue().ownerId());
        assertEquals(tradeId, updated.getValue().hypotheticalTradeId());
        assertEquals("SU26238RMFS4", updated.getValue().isin());
        assertEquals(15, updated.getValue().positionSize());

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
                .thenReturn(new ScenarioResultServiceDto(scenarioId, Scenario.ScenarioStatus.PARSING, List.of()));
        when(riskMetricService.getAllResultsByHypotheticalTradeId(userId, tradeId)).thenReturn(List.of());

        HttpResponse<String> scenarioResult = request("GET",
                "calculator/result/risk-metric/scenario/" + scenarioId, userId, null);
        assertEquals(200, scenarioResult.statusCode());
        JsonNode scenarioBody = objectMapper.readTree(scenarioResult.body());
        assertEquals(scenarioId.toString(), scenarioBody.get("scenarioId").asText());
        assertEquals("PARSING", scenarioBody.get("status").asText());

        HttpResponse<String> tradeResult = request("GET",
                "calculator/result/risk-metric/hypothetical-trade/" + tradeId, userId, null);
        assertEquals(200, tradeResult.statusCode());
        assertTrue(objectMapper.readTree(tradeResult.body()).isArray());

        assertEquals(202, request("POST", "calculator/hypothetical-trade", userId,
                "\"" + tradeId + "\"").statusCode());
        verify(riskMetricCalculationService).calculateHypotheticalTrade(userId, tradeId);
        assertEquals(202, request("POST", "calculator/scenario", userId,
                "\"" + scenarioId + "\"").statusCode());
        verify(riskMetricCalculationService).calculateScenario(userId, scenarioId);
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

    @Test
    void invalidInputIsAnsweredWith400AndMessageForUser() throws Exception {
        UUID userId = UUID.randomUUID();
        UUID scenarioId = UUID.randomUUID();

        HttpResponse<String> typo = request("POST", "hypothetical-trade?scenarioId=" + scenarioId, userId,
                "{\"isin\":\"RU000A1038V7\",\"positionSize\":12,\"riskMetrics\":[\"DV01\"]}");
        assertErrorStartsWith(typo, 400, "Check digit of the ISIN does not match its other characters");

        HttpResponse<String> emptyName = request("POST", "scenario", userId, "{\"name\":\"  \"}");
        assertError(emptyName, 400, "Name of the scenario is required");

        HttpResponse<String> notUuid = request("DELETE", "scenario?scenarioId=undefined", userId, null);
        assertErrorStartsWith(notUuid, 400, "Parameter of the request is not valid");

        HttpResponse<String> unknownMetric = request("PUT", "risk-metric?hypotheticalTradeId=" + UUID.randomUUID(),
                userId, "[\"DV02\"]");
        assertErrorStartsWith(unknownMetric, 400, "Body of the request cannot be read");

        verifyNoInteractions(scenarioService, tradeService, riskMetricService);
    }

    @Test
    void unknownEndpointIsAnsweredWithJsonError() throws Exception {
        HttpResponse<String> response = request("GET", "unknown", UUID.randomUUID(), null);

        assertErrorStartsWith(response, 404, "Endpoint is not found");
    }

    @Test
    void rejectsUnsupportedMethodBeforeCallingServices() throws Exception {
        var response = request("PATCH", "scenario", UUID.randomUUID(), null);

        assertErrorStartsWith(response, 405, "Method is not allowed");
        verifyNoInteractions(scenarioService);
    }

    @Test
    void rejectsIncompatibleJsonHeaders() throws Exception {
        var endpoint = baseUri.resolve("api/v1/scenario");
        String userId = UUID.randomUUID().toString();
        var post = HttpRequest.newBuilder(endpoint).header("X-User-Id", userId)
                .header("Content-Type", "text/plain").POST(HttpRequest.BodyPublishers.ofString("{}")).build();
        var get = HttpRequest.newBuilder(endpoint).header("X-User-Id", userId)
                .header("Accept", "text/plain").GET().build();

        assertErrorStartsWith(client.send(post, HttpResponse.BodyHandlers.ofString()), 415,
                "Content-Type of the request is not supported");
        assertErrorStartsWith(client.send(get, HttpResponse.BodyHandlers.ofString()), 406,
                "Response can be sent only as JSON");
        verifyNoInteractions(scenarioService);
    }

    @Test
    void unexpectedFailuresExposeOnlyAnErrorId() throws Exception {
        UUID userId = UUID.randomUUID();
        when(scenarioService.getPaginatedScenarios(userId, new PaginationData(0, 5)))
                .thenThrow(new IllegalStateException("Internal database details"));

        var response = request("GET", "scenario", userId, null);

        String prefix = "Internal error of the risk service; errorId=";
        assertErrorStartsWith(response, 500, prefix);
        String message = objectMapper.readTree(response.body()).get("message").asText();
        assertEquals(prefix + UUID.fromString(message.substring(prefix.length())), message);
        assertFalse(response.body().contains("Internal database details"));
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
        assertEquals(status, response.statusCode(), response.body());
        JsonNode body = objectMapper.readTree(response.body());
        assertEquals(message, body.get("message").asText());
        assertTrue(body.get("probableSolution").asText().length() > 0);
    }

    private void assertErrorStartsWith(HttpResponse<String> response, int status, String messageStart)
            throws Exception {
        assertEquals(status, response.statusCode(), response.body());
        JsonNode body = objectMapper.readTree(response.body());
        assertTrue(body.get("message").asText().startsWith(messageStart), response.body());
        assertTrue(body.get("probableSolution").asText().length() > 0);
    }
}
