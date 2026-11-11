package team.anonyms.stockcalculator.riskmetricservice.service.kafka;

import com.fasterxml.jackson.databind.ObjectMapper;
import io.quarkus.test.InjectMock;
import io.quarkus.test.TestTransaction;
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
import org.mockito.ArgumentCaptor;
import team.anonyms.stockcalculator.riskmetricservice.dto.service.kafka.ParsingResult;
import team.anonyms.stockcalculator.riskmetricservice.entity.HypotheticalTrade;
import team.anonyms.stockcalculator.riskmetricservice.entity.RiskMetric;
import team.anonyms.stockcalculator.riskmetricservice.entity.Scenario;
import team.anonyms.stockcalculator.riskmetricservice.repository.HypotheticalTradeRepository;
import team.anonyms.stockcalculator.riskmetricservice.repository.RiskMetricRepository;
import team.anonyms.stockcalculator.riskmetricservice.repository.ScenarioRepository;
import team.anonyms.stockcalculator.riskmetricservice.service.CalculatorService;
import team.anonyms.stockcalculator.riskmetricservice.support.KafkaTestProfile;

import java.math.BigDecimal;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.fail;
import static org.mockito.Mockito.timeout;
import static org.mockito.Mockito.verify;

@QuarkusTest
@TestProfile(KafkaTestProfile.class)
class KafkaMessagingIntegrationTest {
    @ConfigProperty(name = "kafka.bootstrap.servers") String bootstrapServers;
    @Inject ObjectMapper objectMapper;
    @Inject KafkaProducerService producerService;
    @Inject ScenarioRepository scenarioRepository;
    @Inject HypotheticalTradeRepository tradeRepository;
    @Inject RiskMetricRepository riskMetricRepository;
    @InjectMock CalculatorService calculatorService;

    @Test
    @TestTransaction
    void publishesRequestedMetricAsJsonToKafka() throws Exception {
        UUID ownerId = UUID.randomUUID();
        Scenario scenario = Scenario.builder()
                .ownerId(ownerId)
                .name("Kafka " + UUID.randomUUID())
                .status(Scenario.ScenarioStatus.CREATED)
                .build();
        scenarioRepository.persistAndFlush(scenario);
        HypotheticalTrade trade = HypotheticalTrade.builder()
                .scenario(scenario).isin("RU-KAFKA").positionSize(4).build();
        tradeRepository.persistAndFlush(trade);
        riskMetricRepository.persistAndFlush(RiskMetric.builder()
                .hypotheticalTrade(trade).type(RiskMetric.Type.DV01).build());

        producerService.calculateRiskMetricForHypotheticalTrade(ownerId, trade.getId());

        try (KafkaConsumer<String, String> consumer = new KafkaConsumer<>(Map.of(
                ConsumerConfig.BOOTSTRAP_SERVERS_CONFIG, bootstrapServers,
                ConsumerConfig.GROUP_ID_CONFIG, "risk-test-" + UUID.randomUUID(),
                ConsumerConfig.AUTO_OFFSET_RESET_CONFIG, "earliest",
                ConsumerConfig.KEY_DESERIALIZER_CLASS_CONFIG, StringDeserializer.class,
                ConsumerConfig.VALUE_DESERIALIZER_CLASS_CONFIG, StringDeserializer.class
        ))) {
            consumer.subscribe(List.of("parsing.requests"));
            long deadline = System.nanoTime() + Duration.ofSeconds(15).toNanos();
            while (System.nanoTime() < deadline) {
                for (var record : consumer.poll(Duration.ofMillis(500))) {
                    var message = objectMapper.readTree(record.value());
                    if (scenario.getId().toString().equals(message.path("scenarioId").asText())) {
                        assertEquals("RU-KAFKA", message.path("isin").asText());
                        assertEquals("DV01", message.path("riskMetrics").get(0).asText());
                        return;
                    }
                }
            }
        }
        fail("No parsing request for the scenario arrived in Kafka");
    }

    @Test
    void consumesJsonFromKafkaAndPassesTypedResultToCalculator() throws Exception {
        UUID scenarioId = UUID.randomUUID();
        UUID snapshotId = UUID.randomUUID();
        ParsingResult sent = new ParsingResult(
                scenarioId, "RU-KAFKA", "BOND", snapshotId, RiskMetric.Type.DV01,
                new BigDecimal("1000"), new BigDecimal("98.5"), "RUB", BigDecimal.ONE,
                objectMapper.readTree("{\"modifiedDuration\":2.5,\"convexity\":3.0,\"accruedCouponIncome\":1.5}")
        );
        try (KafkaProducer<String, String> producer = new KafkaProducer<>(Map.of(
                ProducerConfig.BOOTSTRAP_SERVERS_CONFIG, bootstrapServers,
                ProducerConfig.KEY_SERIALIZER_CLASS_CONFIG, StringSerializer.class,
                ProducerConfig.VALUE_SERIALIZER_CLASS_CONFIG, StringSerializer.class
        ))) {
            producer.send(new ProducerRecord<>("parsing.results", objectMapper.writeValueAsString(sent)))
                    .get(10, TimeUnit.SECONDS);
        }

        ArgumentCaptor<ParsingResult> captured = ArgumentCaptor.forClass(ParsingResult.class);
        verify(calculatorService, timeout(15_000)).calculateRiskMetric(captured.capture());
        assertEquals(scenarioId, captured.getValue().scenarioId());
        assertEquals(snapshotId, captured.getValue().instrumentSnapshotId());
        assertEquals("RU-KAFKA", captured.getValue().isin());
        assertEquals(RiskMetric.Type.DV01, captured.getValue().riskMetric());
        assertEquals(0, new BigDecimal("98.5").compareTo(captured.getValue().cleanPrice()));
        assertNotNull(captured.getValue().instrumentDetails().get("modifiedDuration"));
    }
}
