package team.anonyms.stockcalculator.riskmetricservice.support;

import io.quarkus.test.junit.QuarkusTestProfile;

import java.util.Map;
import java.util.List;

public class DatabaseTestProfile implements QuarkusTestProfile {
    @Override
    public Map<String, String> getConfigOverrides() {
        return Map.of(
                "quarkus.datasource.devservices.enabled", "false",
                "mp.messaging.incoming.parsing-results.enabled", "false",
                "mp.messaging.outgoing.parsing-requests.enabled", "false"
        );
    }

    @Override
    public List<TestResourceEntry> testResources() {
        return List.of(new TestResourceEntry(PostgresTestResource.class));
    }
}
