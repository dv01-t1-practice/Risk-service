package team.anonyms.stockcalculator.riskmetricservice.service.kafka;

import io.quarkus.test.InjectMock;
import io.quarkus.test.component.QuarkusComponentTest;
import jakarta.inject.Inject;
import org.eclipse.microprofile.reactive.messaging.Channel;
import org.eclipse.microprofile.reactive.messaging.Emitter;
import org.junit.jupiter.api.Test;
import team.anonyms.stockcalculator.riskmetricservice.dto.service.kafka.ParsingRequest;

import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;

import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Which trades are requested and when is tested with {@code RiskMetricCalculationService} in
 * {@code RiskWorkflowIntegrationTest}; this service only sends the requests
 */
@QuarkusComponentTest
class KafkaProducerServiceTest {
    @InjectMock
    @Channel("parsing-requests")
    Emitter<ParsingRequest> emitter;

    @Inject
    KafkaProducerService service;

    @Test
    void sendsParsingRequestToItsChannel() {
        ParsingRequest request = new ParsingRequest(UUID.randomUUID(), UUID.randomUUID(), "RU000A1038V6");
        CompletableFuture<Void> received = new CompletableFuture<>();
        when(emitter.send(request)).thenReturn(received);

        // Completed when Kafka has received the request
        assertSame(received, service.sendParsingRequest(request));
        verify(emitter).send(request);
    }

    @Test
    void reportsRequestKafkaHasNotReceived() {
        ParsingRequest request = new ParsingRequest(UUID.randomUUID(), UUID.randomUUID(), "RU000A1038V6");
        IllegalStateException failure = new IllegalStateException("Kafka is unavailable");
        when(emitter.send(request)).thenReturn(CompletableFuture.failedFuture(failure));

        CompletableFuture<Void> sent = service.sendParsingRequest(request).toCompletableFuture();

        // So the caller marks the trade FAILED instead of leaving it PARSING
        assertTrue(sent.isCompletedExceptionally());
        assertSame(failure, assertThrows(ExecutionException.class, sent::get).getCause());
    }
}
