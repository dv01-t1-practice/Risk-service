package team.anonyms.stockcalculator.riskmetricservice.support;

import io.quarkus.test.junit.QuarkusTestProfile;

import java.util.List;
import java.util.Map;

/**
 * Postgres and Kafka in containers. Redis is not started: snapshots are not cached, so every calculation requests its
 * snapshot from the parsing service, as it does in production while Redis is unavailable.
 */
public class KafkaTestProfile implements QuarkusTestProfile {
    @Override
    public Map<String, String> getConfigOverrides() {
        return Map.of(
                "quarkus.datasource.devservices.enabled", "false",
                "quarkus.kafka.devservices.enabled", "false",
                "quarkus.redis.devservices.enabled", "false",
                // Nothing listens on the port, so requests to Redis fail at once
                "quarkus.redis.hosts", "redis://localhost:1",
                "mp.messaging.incoming.parsing-results.auto.offset.reset", "earliest"
        );
    }

    @Override
    public List<TestResourceEntry> testResources() {
        return List.of(
                new TestResourceEntry(PostgresTestResource.class),
                new TestResourceEntry(KafkaTestResource.class)
        );
    }
}
