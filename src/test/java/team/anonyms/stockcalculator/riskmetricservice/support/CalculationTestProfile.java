package team.anonyms.stockcalculator.riskmetricservice.support;

import io.quarkus.test.common.QuarkusTestResourceLifecycleManager;
import org.testcontainers.containers.GenericContainer;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

public class CalculationTestProfile extends DatabaseTestProfile {
    @Override
    public Map<String, String> getConfigOverrides() {
        var config = new HashMap<>(super.getConfigOverrides());
        config.put("quarkus.http.test-port", "0");
        config.put("quarkus.scheduler.enabled", "false");
        config.put("quarkus.redis.devservices.enabled", "false");
        config.put("risk.parsing-timeout", "PT10M");
        return config;
    }

    @Override
    public List<TestResourceEntry> testResources() {
        return List.of(new TestResourceEntry(PostgresTestResource.class), new TestResourceEntry(RedisResource.class));
    }

    public static class RedisResource implements QuarkusTestResourceLifecycleManager {
        private final String password = UUID.randomUUID().toString();
        private final GenericContainer<?> redis = new GenericContainer<>("redis:8-alpine")
                .withExposedPorts(6379)
                .withCommand("redis-server", "--requirepass", password);

        @Override
        public Map<String, String> start() {
            redis.start();
            return Map.of(
                    "quarkus.redis.hosts", "redis://" + redis.getHost() + ":" + redis.getMappedPort(6379),
                    "quarkus.redis.password", password
            );
        }

        @Override
        public void stop() {
            redis.stop();
        }
    }
}
