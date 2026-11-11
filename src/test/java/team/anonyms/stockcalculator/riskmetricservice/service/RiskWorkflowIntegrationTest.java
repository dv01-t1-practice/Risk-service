package team.anonyms.stockcalculator.riskmetricservice.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.quarkus.test.common.http.TestHTTPResource;
import io.quarkus.test.junit.QuarkusTest;
import io.quarkus.test.junit.TestProfile;
import jakarta.inject.Inject;
import org.apache.kafka.clients.consumer.ConsumerConfig;
import org.apache.kafka.clients.consumer.KafkaConsumer;
import org.apache.kafka.clients.producer.KafkaProducer;
import org.apache.kafka.clients.producer.ProducerConfig;
import org.apache.kafka.clients.producer.ProducerRecord;
import org.apache.kafka.common.serialization.StringDeserializer;
import org.apache.kafka.common.serialization.StringSerializer;
import org.eclipse.microprofile.config.inject.ConfigProperty;
import org.junit.jupiter.api.Test;
import team.anonyms.stockcalculator.riskmetricservice.dto.service.kafka.ParsingResult;
import team.anonyms.stockcalculator.riskmetricservice.entity.HypotheticalTrade;
import team.anonyms.stockcalculator.riskmetricservice.entity.RiskMetric;
import team.anonyms.stockcalculator.riskmetricservice.repository.HypotheticalTradeRepository;
import team.anonyms.stockcalculator.riskmetricservice.repository.RiskMetricCalculationResultRepository;
import team.anonyms.stockcalculator.riskmetricservice.repository.RiskMetricRepository;
import team.anonyms.stockcalculator.riskmetricservice.support.KafkaTestProfile;

import java.math.BigDecimal;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.fail;

@QuarkusTest
@TestProfile(KafkaTestProfile.class)
class RiskWorkflowIntegrationTest {
    @TestHTTPResource("/") URI baseUri;
    @ConfigProperty(name = "kafka.bootstrap.servers") String bootstrapServers;
    @Inject ObjectMapper objectMapper;
    @Inject HypotheticalTradeRepository tradeRepository;
    @Inject RiskMetricRepository metricRepository;
    @Inject RiskMetricCalculationResultRepository resultRepository;

    private final HttpClient client = HttpClient.newHttpClient();

    @Test
    void createsTradeRequestsParsingAndExposesCalculatedDv01() throws Exception {
        UUID ownerId = UUID.randomUUID();
        String scenarioName = "Workflow " + UUID.randomUUID();
        assertEquals(201, request("POST", "scenario", ownerId,
                "{\"name\":\"" + scenarioName + "\",\"hypotheticalTrades\":[]}").statusCode());

        JsonNode scenarios = objectMapper.readTree(request("GET", "scenario", ownerId, null).body());
        assertEquals(1, scenarios.size());
        UUID scenarioId = UUID.fromString(scenarios.get(0).get("id").asText());

        assertEquals(201, request("POST", "hypothetical-trade?scenarioId=" + scenarioId, ownerId,
                "{\"isin\":\"RU-WORKFLOW\",\"positionSize\":2,\"riskMetrics\":[\"DV01\"]}")
                .statusCode());
        JsonNode trades = objectMapper.readTree(request("GET",
                "hypothetical-trade?scenarioId=" + scenarioId, ownerId, null).body());
        assertEquals(1, trades.size());
        UUID tradeId = UUID.fromString(trades.get(0).get("id").asText());
        assertEquals("DV01", trades.get(0).get("type").get(0).asText());

        assertEquals(202, request("POST", "calculator/hypothetical-trade", ownerId,
                "\"" + tradeId + "\"").statusCode());
        awaitParsingRequest(scenarioId, "RU-WORKFLOW");

        UUID snapshotId = UUID.randomUUID();
        ParsingResult parsed = new ParsingResult(
                scenarioId, "RU-WORKFLOW", "BOND", snapshotId, RiskMetric.Type.DV01,
                new BigDecimal("1000"), new BigDecimal("100"), "RUB", BigDecimal.ONE,
                objectMapper.readTree("{\"couponType\":\"FIXED\",\"paymentPeriod\":\"ANNUAL\","
                        + "\"couponIncomePerPeriod\":0,\"accruedCouponIncome\":0,"
                        + "\"modifiedDuration\":1,\"convexity\":0}")
        );
        try (KafkaProducer<String, String> producer = new KafkaProducer<>(Map.of(
                ProducerConfig.BOOTSTRAP_SERVERS_CONFIG, bootstrapServers,
                ProducerConfig.KEY_SERIALIZER_CLASS_CONFIG, StringSerializer.class,
                ProducerConfig.VALUE_SERIALIZER_CLASS_CONFIG, StringSerializer.class
        ))) {
            producer.send(new ProducerRecord<>("parsing.results", objectMapper.writeValueAsString(parsed)))
                    .get(10, TimeUnit.SECONDS);
        }

        HypotheticalTrade storedTrade = tradeRepository.findById(tradeId);
        List<RiskMetric> metrics = metricRepository.findAllRiskMetricsByHypotheticalTrade(storedTrade);
        assertEquals(1, metrics.size());
        UUID metricId = metrics.getFirst().getId();
        long deadline = System.nanoTime() + Duration.ofSeconds(15).toNanos();
        while (resultRepository.findById(metricId) == null && System.nanoTime() < deadline) {
            Thread.sleep(100);
        }
        assertNotNull(resultRepository.findById(metricId), "Kafka result was not persisted");

        HttpResponse<String> result = request("GET",
                "calculator/result/risk-metric/hypothetical-trade/" + tradeId, ownerId, null);
        assertEquals(200, result.statusCode());
        JsonNode body = objectMapper.readTree(result.body());
        assertEquals(1, body.size());
        assertEquals(snapshotId.toString(), body.get(0).get("instrumentSnapshotId").asText());
        JsonNode metric = body.get(0).get("calculatedRiskMetric");
        assertEquals("DV01", metric.get("type").asText());
        assertEquals(0, new BigDecimal("-0.2")
                .compareTo(metric.get("calculatedRiskMetric").decimalValue()));
        assertEquals(0, new BigDecimal("2000")
                .compareTo(metric.get("riskMetricResultDetails").get("fairValueInRubles").decimalValue()));
    }

    private void awaitParsingRequest(UUID scenarioId, String isin) throws Exception {
        try (KafkaConsumer<String, String> consumer = new KafkaConsumer<>(Map.of(
                ConsumerConfig.BOOTSTRAP_SERVERS_CONFIG, bootstrapServers,
                ConsumerConfig.GROUP_ID_CONFIG, "workflow-test-" + UUID.randomUUID(),
                ConsumerConfig.AUTO_OFFSET_RESET_CONFIG, "earliest",
                ConsumerConfig.KEY_DESERIALIZER_CLASS_CONFIG, StringDeserializer.class,
                ConsumerConfig.VALUE_DESERIALIZER_CLASS_CONFIG, StringDeserializer.class
        ))) {
            consumer.subscribe(List.of("parsing.requests"));
            long deadline = System.nanoTime() + Duration.ofSeconds(15).toNanos();
            while (System.nanoTime() < deadline) {
                for (var record : consumer.poll(Duration.ofMillis(500))) {
                    JsonNode message = objectMapper.readTree(record.value());
                    if (scenarioId.toString().equals(message.path("scenarioId").asText())) {
                        assertEquals(isin, message.path("isin").asText());
                        assertEquals("DV01", message.path("riskMetrics").get(0).asText());
                        return;
                    }
                }
            }
        }
        fail("No parsing request for the scenario arrived in Kafka");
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
