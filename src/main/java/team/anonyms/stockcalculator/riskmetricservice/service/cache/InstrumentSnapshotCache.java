package team.anonyms.stockcalculator.riskmetricservice.service.cache;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.quarkus.redis.datasource.RedisDataSource;
import io.quarkus.redis.datasource.value.ValueCommands;
import jakarta.enterprise.context.ApplicationScoped;
import lombok.extern.slf4j.Slf4j;
import org.eclipse.microprofile.config.inject.ConfigProperty;
import team.anonyms.stockcalculator.riskmetricservice.dto.service.kafka.ParsingResult;

import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.Collection;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Snapshots of instruments in Redis. A snapshot is kept till the end of the day window it is taken in: from 00:00 till
 * 24:00 of {@code risk.snapshot-window-zone} (GMT+3), the same windows the parsing service reuses snapshots in. So
 * calculations within the window do not request the parsing service. Windows are fixed, not floating: a snapshot taken
 * at 23:59 is kept for a minute.
 * <p>
 * Redis is only a cache: if it is unavailable, snapshots are not found and are requested from the parsing service.
 */
@Slf4j
@ApplicationScoped
public class InstrumentSnapshotCache {
    static final String KEY_PREFIX = "instrument-snapshot:";

    private final ValueCommands<String, String> values;
    private final ObjectMapper objectMapper;
    private final ZoneId windowZone;

    public InstrumentSnapshotCache(
            RedisDataSource redisDataSource,
            ObjectMapper objectMapper,
            @ConfigProperty(name = "risk.snapshot-window-zone", defaultValue = "Europe/Moscow") String windowZone
    ) {
        this.values = redisDataSource.value(String.class);
        this.objectMapper = objectMapper;
        this.windowZone = ZoneId.of(windowZone);
    }

    /**
     * @param codes ISINs or MOEX codes of instruments as they are entered in hypothetical trades
     * @return snapshots of the current window by {@link #normalize(String) normalized} codes; codes without snapshots
     * are absent
     */
    public Map<String, ParsingResult.InstrumentSnapshot> findAll(Collection<String> codes) {
        String[] keys = codes.stream().map(InstrumentSnapshotCache::key).distinct().toArray(String[]::new);
        if (keys.length == 0) {
            return Map.of();
        }

        Map<String, String> cached;
        try {
            cached = values.mget(keys);
        } catch (RuntimeException e) {
            log.atWarn()
                    .setMessage("Snapshots cannot be read from Redis, so they are requested from the parsing service")
                    .addKeyValue("error", e.toString())
                    .log();
            return Map.of();
        }

        Instant now = Instant.now();
        Map<String, ParsingResult.InstrumentSnapshot> snapshots = new HashMap<>();
        cached.forEach((key, json) -> {
            if (json == null) {
                return;
            }

            try {
                ParsingResult.InstrumentSnapshot snapshot = objectMapper.readValue(
                        json,
                        ParsingResult.InstrumentSnapshot.class
                );

                // Redis removes it at the end of its window, but the clock of Redis may differ
                if (remainingTtl(snapshot.fetchedAt(), now, windowZone).isPositive()) {
                    snapshots.put(key.substring(KEY_PREFIX.length()), snapshot);
                }
            } catch (JsonProcessingException e) {
                log.atWarn()
                        .setMessage("Snapshot in Redis cannot be read, so it is requested from the parsing service")
                        .addKeyValue("key", key)
                        .addKeyValue("error", e.getOriginalMessage())
                        .log();
            }
        });

        return snapshots;
    }

    /**
     * Saves the snapshot by the requested code and by the ISIN of the instrument, which may differ: e.g. a MOEX code
     * is requested. Nothing is saved if the window of the snapshot has passed.
     */
    public void put(String requestedCode, ParsingResult.InstrumentSnapshot snapshot) {
        long ttlSeconds = remainingTtl(snapshot.fetchedAt(), Instant.now(), windowZone).toSeconds();
        if (ttlSeconds <= 0) {
            return;
        }

        Set<String> keys = new LinkedHashSet<>();
        keys.add(key(requestedCode));
        if (snapshot.isin() != null) {
            keys.add(key(snapshot.isin()));
        }

        try {
            String json = objectMapper.writeValueAsString(snapshot);
            keys.forEach(key -> values.setex(key, ttlSeconds, json));
        } catch (JsonProcessingException | RuntimeException e) {
            log.atWarn()
                    .setMessage("Snapshot cannot be saved to Redis")
                    .addKeyValue("keys", keys)
                    .addKeyValue("error", e.toString())
                    .log();
        }
    }

    /**
     * @return codes as the parsing service looks instruments up: without spaces around and in upper case
     */
    public static String normalize(String code) {
        return code == null ? "" : code.strip().toUpperCase(Locale.ROOT);
    }

    /**
     * @return time till the end of the day window the snapshot is taken in; zero if the window has passed or the time
     * of the snapshot is unknown
     */
    static Duration remainingTtl(Instant fetchedAt, Instant now, ZoneId windowZone) {
        if (fetchedAt == null) {
            return Duration.ZERO;
        }

        Instant windowEnd = LocalDate.ofInstant(fetchedAt, windowZone).plusDays(1).atStartOfDay(windowZone).toInstant();
        Duration remaining = Duration.between(now, windowEnd);

        return remaining.isNegative() ? Duration.ZERO : remaining;
    }

    private static String key(String code) {
        return KEY_PREFIX + normalize(code);
    }
}
