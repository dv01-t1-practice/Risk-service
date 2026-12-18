package team.anonyms.stockcalculator.riskmetricservice.service.kafka;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.quarkus.test.InjectMock;
import io.quarkus.test.junit.QuarkusTest;
import io.quarkus.test.junit.TestProfile;
import jakarta.inject.Inject;
import org.eclipse.microprofile.config.inject.ConfigProperty;
import org.junit.jupiter.api.Test;
import team.anonyms.stockcalculator.riskmetricservice.dto.service.kafka.ParsingRequest;
import team.anonyms.stockcalculator.riskmetricservice.dto.service.kafka.ParsingResult;
import team.anonyms.stockcalculator.riskmetricservice.service.RiskMetricCalculationService;
import team.anonyms.stockcalculator.riskmetricservice.support.KafkaTestClient;
import team.anonyms.stockcalculator.riskmetricservice.support.KafkaTestProfile;

import java.time.Instant;
import java.util.UUID;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.timeout;
import static org.mockito.Mockito.verify;

/**
 * JSON of the Kafka contract with the parsing service: the requests the risk service sends and the results it reads
 */
@QuarkusTest
@TestProfile(KafkaTestProfile.class)
class KafkaMessagingIntegrationTest {
    @ConfigProperty(name = "kafka.bootstrap.servers") String bootstrapServers;
    @Inject ObjectMapper objectMapper;
    @Inject KafkaProducerService producerService;
    @InjectMock RiskMetricCalculationService riskMetricCalculationService;

    @Test
    void publishesParsingRequestAsJsonToKafka() throws Exception {
        ParsingRequest request = new ParsingRequest(UUID.randomUUID(), UUID.randomUUID(), "RU000A1038V6");

        producerService.sendParsingRequest(request).toCompletableFuture().get(10, TimeUnit.SECONDS);

        JsonNode message = kafka().await("parsing.requests", "hypotheticalTradeId", request.hypotheticalTradeId());
        assertEquals(request.scenarioId().toString(), message.path("scenarioId").asText());
        assertEquals("RU000A1038V6", message.path("isin").asText());
    }

    @Test
    void consumesParsingResultFromKafkaAsTypedResult() throws Exception {
        ParsingResult sent = new ParsingResult(
                UUID.randomUUID(),
                UUID.randomUUID(),
                "SU26238RMFS4",
                ParsingResult.Status.SUCCESS,
                null,
                new ParsingResult.InstrumentSnapshot(
                        UUID.randomUUID(),
                        "BOND",
                        "SU26238RMFS4",
                        "SU26238RMFS4",
                        "TQOB",
                        "OFZ 26238",
                        "OFZ-PD 26238",
                        "MOEX",
                        Instant.parse("2026-12-07T12:00:00Z"),
                        objectMapper.readTree("{\"cleanPrice\":51.445,\"durationDays\":2442}")
                )
        );

        kafka().send("parsing.results", sent);

        verify(riskMetricCalculationService, timeout(30_000)).handleParsingResult(sent);
    }

    @Test
    void consumesFailedParsingResult() throws Exception {
        ParsingResult sent = new ParsingResult(
                UUID.randomUUID(),
                UUID.randomUUID(),
                "RU000A1038V6",
                ParsingResult.Status.FAILED,
                "Instrument is not found on MOEX; isin=RU000A1038V6",
                null
        );

        kafka().send("parsing.results", sent);

        verify(riskMetricCalculationService, timeout(30_000)).handleParsingResult(sent);
    }

    private KafkaTestClient kafka() {
        return new KafkaTestClient(bootstrapServers, objectMapper);
    }
}
