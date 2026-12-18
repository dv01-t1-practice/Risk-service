package team.anonyms.stockcalculator.riskmetricservice.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.quarkus.test.common.http.TestHTTPResource;
import io.quarkus.test.junit.QuarkusTest;
import io.quarkus.test.junit.TestProfile;
import jakarta.inject.Inject;
import org.eclipse.microprofile.config.inject.ConfigProperty;
import org.junit.jupiter.api.Test;
import team.anonyms.stockcalculator.riskmetricservice.dto.service.kafka.ParsingResult;
import team.anonyms.stockcalculator.riskmetricservice.support.KafkaTestClient;
import team.anonyms.stockcalculator.riskmetricservice.support.KafkaTestProfile;

import java.io.IOException;
import java.io.InputStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.time.Instant;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * The whole calculation through the API and Kafka, with this test as the parsing service. Redis is not available in
 * {@link KafkaTestProfile}, so every calculation requests a snapshot.
 */
@QuarkusTest
@TestProfile(KafkaTestProfile.class)
class RiskWorkflowIntegrationTest {
    private static final Duration WAIT = Duration.ofSeconds(30);

    @TestHTTPResource("/") URI baseUri;
    @ConfigProperty(name = "kafka.bootstrap.servers") String bootstrapServers;
    @Inject ObjectMapper objectMapper;

    private final HttpClient client = HttpClient.newHttpClient();

    @Test
    void calculatesDv01OfTradeFromSnapshotSentByParsingService() throws Exception {
        UUID ownerId = UUID.randomUUID();
        UUID scenarioId = createScenario(ownerId);
        UUID tradeId = createTrade(ownerId, scenarioId, "SU26238RMFS4", 2);

        assertEquals(202, request("POST", "calculator/hypothetical-trade", ownerId, "\"" + tradeId + "\"")
                .statusCode());

        JsonNode parsingRequest = kafka().await("parsing.requests", "hypotheticalTradeId", tradeId);
        assertEquals(scenarioId.toString(), parsingRequest.path("scenarioId").asText());
        assertEquals("SU26238RMFS4", parsingRequest.path("isin").asText());
        // The results are not final until the parsing service answers
        JsonNode waiting = scenarioResult(ownerId, scenarioId);
        assertEquals("PARSING", waiting.path("status").asText());
        assertEquals("PARSING", waiting.path("scenarioRiskMetrics").get(0).path("calculationStatus").asText());

        UUID snapshotId = UUID.randomUUID();
        kafka().send("parsing.results", new ParsingResult(
                scenarioId, tradeId, "SU26238RMFS4", ParsingResult.Status.SUCCESS, null, snapshot(snapshotId)));

        JsonNode trade = awaitScenarioStatus(ownerId, scenarioId, "CALCULATED").path("scenarioRiskMetrics").get(0);
        assertEquals(tradeId.toString(), trade.path("hypotheticalTradeId").asText());
        assertEquals("CALCULATED", trade.path("calculationStatus").asText());
        assertEquals("", trade.path("calculationError").asText(""));
        JsonNode result = trade.path("hypotheticalTradeResults").get(0);
        assertEquals(snapshotId.toString(), result.path("instrumentSnapshotId").asText());
        JsonNode metric = result.path("calculatedRiskMetric");
        assertEquals("DV01", metric.path("type").asText());
        // 2 bonds: 1/50 of DV01 and of fair value of 100 bonds of OFZ 26238 in BondAnalyticsTest
        assertEquals(-0.629051629668, metric.path("calculatedRiskMetric").asDouble(), 1e-6);
        assertEquals(1_093.86, metric.path("riskMetricResultDetails").path("fairValueInRubles").asDouble(), 1e-9);
    }

    @Test
    void marksTradeFailedWhenParsingServiceCannotFindInstrument() throws Exception {
        UUID ownerId = UUID.randomUUID();
        UUID scenarioId = createScenario(ownerId);
        UUID tradeId = createTrade(ownerId, scenarioId, "RU000A1038V6", 10);

        assertEquals(202, request("POST", "calculator/scenario", ownerId, "\"" + scenarioId + "\"").statusCode());
        kafka().await("parsing.requests", "hypotheticalTradeId", tradeId);

        String error = "Instrument is not found on MOEX; isin=RU000A1038V6";
        kafka().send("parsing.results", new ParsingResult(
                scenarioId, tradeId, "RU000A1038V6", ParsingResult.Status.FAILED, error, null));

        // A failed trade is final, so the scenario is calculated
        JsonNode trade = awaitScenarioStatus(ownerId, scenarioId, "CALCULATED").path("scenarioRiskMetrics").get(0);
        assertEquals("FAILED", trade.path("calculationStatus").asText());
        assertEquals(error, trade.path("calculationError").asText());
        assertEquals(0, trade.path("hypotheticalTradeResults").size());
    }

    private UUID createScenario(UUID ownerId) throws Exception {
        String name = "Workflow " + UUID.randomUUID();
        assertEquals(201, request("POST", "scenario", ownerId,
                "{\"name\":\"" + name + "\",\"hypotheticalTrades\":[]}").statusCode());

        JsonNode scenarios = objectMapper.readTree(request("GET", "scenario", ownerId, null).body());
        assertEquals(1, scenarios.size());
        assertEquals(name, scenarios.get(0).path("name").asText());
        return UUID.fromString(scenarios.get(0).path("id").asText());
    }

    private UUID createTrade(UUID ownerId, UUID scenarioId, String isin, int positionSize) throws Exception {
        assertEquals(201, request("POST", "hypothetical-trade?scenarioId=" + scenarioId, ownerId,
                "{\"isin\":\"" + isin + "\",\"positionSize\":" + positionSize + ",\"riskMetrics\":[\"DV01\"]}")
                .statusCode());

        JsonNode trades = objectMapper.readTree(request("GET",
                "hypothetical-trade?scenarioId=" + scenarioId, ownerId, null).body());
        assertEquals(1, trades.size());
        JsonNode trade = trades.get(0);
        assertEquals("DV01", trade.path("type").get(0).asText());
        assertEquals("CREATED", trade.path("calculationStatus").asText());
        return UUID.fromString(trade.path("id").asText());
    }

    private JsonNode scenarioResult(UUID ownerId, UUID scenarioId) throws Exception {
        HttpResponse<String> response = request("GET",
                "calculator/result/risk-metric/scenario/" + scenarioId, ownerId, null);
        assertEquals(200, response.statusCode(), response.body());
        return objectMapper.readTree(response.body());
    }

    /**
     * Results are polled, as the frontend does, until the scenario has the status
     */
    private JsonNode awaitScenarioStatus(UUID ownerId, UUID scenarioId, String status) throws Exception {
        long deadline = System.nanoTime() + WAIT.toNanos();
        JsonNode result = scenarioResult(ownerId, scenarioId);
        while (!status.equals(result.path("status").asText()) && System.nanoTime() < deadline) {
            Thread.sleep(200);
            result = scenarioResult(ownerId, scenarioId);
        }

        assertEquals(status, result.path("status").asText(), result.toString());
        return result;
    }

    /**
     * Snapshot of OFZ 26238 with MOEX data of the fixture {@code bond/SU26238RMFS4.json}
     */
    private ParsingResult.InstrumentSnapshot snapshot(UUID snapshotId) throws IOException {
        try (InputStream details = getClass().getResourceAsStream("/bond/SU26238RMFS4.json")) {
            return new ParsingResult.InstrumentSnapshot(
                    snapshotId,
                    "BOND",
                    "SU26238RMFS4",
                    "SU26238RMFS4",
                    "TQOB",
                    "OFZ 26238",
                    "OFZ-PD 26238",
                    "MOEX",
                    Instant.now(),
                    objectMapper.readTree(details)
            );
        }
    }

    private KafkaTestClient kafka() {
        return new KafkaTestClient(bootstrapServers, objectMapper);
    }

    private HttpResponse<String> request(String method, String path, UUID ownerId, String json) throws Exception {
        HttpRequest.Builder builder = HttpRequest.newBuilder(baseUri.resolve("api/v1/" + path))
                .header("X-User-Id", ownerId.toString());
        if (json != null) {
            builder.header("Content-Type", "application/json");
        }
        builder.method(method, json == null ? HttpRequest.BodyPublishers.noBody()
                : HttpRequest.BodyPublishers.ofString(json));
        return client.send(builder.build(), HttpResponse.BodyHandlers.ofString());
    }
}
