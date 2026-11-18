package team.anonyms.stockcalculator.riskmetricservice.service.cache;

import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.time.Instant;

import static org.junit.jupiter.api.Assertions.assertEquals;

class InstrumentSnapshotCacheTest {
    private static final Duration TTL = Duration.ofMinutes(15);
    private static final Instant NOW = Instant.parse("2026-11-17T12:00:00Z");

    @Test
    void snapshotIsKeptForTheRestOfItsTimeToLive() {
        assertEquals(
                Duration.ofMinutes(5),
                InstrumentSnapshotCache.remainingTtl(NOW.minus(Duration.ofMinutes(10)), NOW, TTL)
        );
    }

    @Test
    void outdatedSnapshotIsNotKept() {
        assertEquals(Duration.ZERO, InstrumentSnapshotCache.remainingTtl(NOW.minus(Duration.ofMinutes(20)), NOW, TTL));
        assertEquals(Duration.ZERO, InstrumentSnapshotCache.remainingTtl(null, NOW, TTL));
    }

    @Test
    void codesAreNormalizedAsTheParsingServiceDoes() {
        assertEquals("RU000A1038V6", InstrumentSnapshotCache.normalize("  ru000a1038v6 "));
        assertEquals("", InstrumentSnapshotCache.normalize(null));
    }
}
