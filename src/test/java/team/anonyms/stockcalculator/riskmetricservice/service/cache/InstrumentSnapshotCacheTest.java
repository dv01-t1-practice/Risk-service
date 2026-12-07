package team.anonyms.stockcalculator.riskmetricservice.service.cache;

import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;

import static org.junit.jupiter.api.Assertions.assertEquals;

class InstrumentSnapshotCacheTest {
    private static final ZoneId MOSCOW = ZoneId.of("Europe/Moscow");
    /**
     * 2026-12-07 15:00 GMT+3: the window lasts till 2026-12-08 00:00 GMT+3, 9 hours more
     */
    private static final Instant NOW = Instant.parse("2026-12-07T12:00:00Z");

    @Test
    void snapshotIsKeptTillTheEndOfItsWindow() {
        // Taken at 10:00 and at 00:00 GMT+3 of the same day
        assertEquals(
                Duration.ofHours(9),
                InstrumentSnapshotCache.remainingTtl(Instant.parse("2026-12-07T07:00:00Z"), NOW, MOSCOW)
        );
        assertEquals(
                Duration.ofHours(9),
                InstrumentSnapshotCache.remainingTtl(Instant.parse("2026-12-06T21:00:00Z"), NOW, MOSCOW)
        );
    }

    @Test
    void snapshotOfPreviousWindowIsNotKept() {
        // Taken at 23:59 GMT+3 of the previous day: windows are fixed, not floating
        assertEquals(
                Duration.ZERO,
                InstrumentSnapshotCache.remainingTtl(Instant.parse("2026-12-06T20:59:00Z"), NOW, MOSCOW)
        );
        assertEquals(Duration.ZERO, InstrumentSnapshotCache.remainingTtl(null, NOW, MOSCOW));
    }

    @Test
    void codesAreNormalizedAsTheParsingServiceDoes() {
        assertEquals("RU000A1038V6", InstrumentSnapshotCache.normalize("  ru000a1038v6 "));
        assertEquals("", InstrumentSnapshotCache.normalize(null));
    }
}
