package team.anonyms.stockcalculator.riskmetricservice.service.cache;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.quarkus.redis.datasource.RedisDataSource;
import io.quarkus.test.junit.QuarkusTest;
import io.quarkus.test.junit.TestProfile;
import jakarta.inject.Inject;
import org.junit.jupiter.api.Test;
import team.anonyms.stockcalculator.riskmetricservice.dto.service.kafka.ParsingResult.InstrumentSnapshot;
import team.anonyms.stockcalculator.riskmetricservice.support.CalculationTestProfile;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

@QuarkusTest
@TestProfile(CalculationTestProfile.class)
class RedisSnapshotIntegrationTest {
    @Inject RedisDataSource redis;
    @Inject InstrumentSnapshotCache cache;
    @Inject ObjectMapper mapper;

    @Test
    void cachesBothRequestedCodeAndCanonicalIsinWithExpiry() {
        InstrumentSnapshot snapshot = snapshot("RU000A1038V6", Instant.now());
        cache.put(" su26238rmfs4 ", snapshot);

        var found = cache.findAll(List.of("SU26238RMFS4", "ru000a1038v6", " RU000A1038V6 ", "missing"));

        assertEquals(Set.of("SU26238RMFS4", "RU000A1038V6"), found.keySet());
        found.forEach((code, value) -> {
            assertEquals(snapshot.id(), value.id());
            long ttl = redis.key().ttl(InstrumentSnapshotCache.KEY_PREFIX + code);
            assertTrue(ttl > 0 && ttl <= Duration.ofDays(1).toSeconds());
        });
    }

    @Test
    void invalidAndStaleEntriesDoNotHideAValidSnapshot() throws JsonProcessingException {
        var values = redis.value(String.class);
        values.set(InstrumentSnapshotCache.KEY_PREFIX + "CORRUPT", "{broken");
        InstrumentSnapshot previous = snapshot("OLD", Instant.now().minus(Duration.ofDays(2)));
        values.set(InstrumentSnapshotCache.KEY_PREFIX + "OLD", mapper.writeValueAsString(previous));
        cache.put("EXPIRED", previous);
        cache.put("CURRENT", snapshot("CURRENT", Instant.now()));

        assertTrue(cache.findAll(List.of()).isEmpty());
        assertNull(values.get(InstrumentSnapshotCache.KEY_PREFIX + "EXPIRED"));
        assertEquals(Set.of("CURRENT"), cache.findAll(List.of("OLD", "CORRUPT", "CURRENT")).keySet());
    }

    private InstrumentSnapshot snapshot(String isin, Instant fetchedAt) {
        return new InstrumentSnapshot(UUID.randomUUID(), "BOND", isin, "SU26238RMFS4", "TQOB",
                "OFZ", "OFZ", "MOEX", fetchedAt, mapper.createObjectNode());
    }
}
