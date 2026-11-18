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
import java.util.Collection;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Latest snapshots of instruments in Redis. A snapshot is kept until its time to live passes since it was taken, so
 * a calculation within this window does not request the parsing service.
 * <p>
 * Redis is only a cache: if it is unavailable, snapshots are not found and are requested from the parsing service.
 */
@Slf4j
@ApplicationScoped
public class InstrumentSnapshotCache {
    static final String KEY_PREFIX = "instrument-snapshot:";

    private final ValueCommands<String, String> values;
    private final ObjectMapper objectMapper;
    private final Duration snapshotTtl;

    public InstrumentSnapshotCache(
            RedisDataSource redisDataSource,
            ObjectMapper objectMapper,
            @ConfigProperty(name = "risk.instrument-snapshot-ttl", defaultValue = "PT15M") Duration snapshotTtl
    ) {
        this.values = redisDataSource.value(String.class);
        this.objectMapper = objectMapper;
        this.snapshotTtl = snapshotTtl;
    }

    /**
     * @param codes ISINs or MOEX codes of instruments as they are entered in hypothetical trades
     * @return snapshots by {@link #normalize(String) normalized} codes; codes without snapshots are absent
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

        Map<String, ParsingResult.InstrumentSnapshot> snapshots = new HashMap<>();
        cached.forEach((key, json) -> {
            if (json == null) {
                return;
            }

            try {
                snapshots.put(
                        key.substring(KEY_PREFIX.length()),
                        objectMapper.readValue(json, ParsingResult.InstrumentSnapshot.class)
                );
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
     * is requested. Nothing is saved if the snapshot is too old.
     */
    public void put(String requestedCode, ParsingResult.InstrumentSnapshot snapshot) {
        long ttlSeconds = remainingTtl(snapshot.fetchedAt(), Instant.now(), snapshotTtl).toSeconds();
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
     * @return time the snapshot stays fresh; zero if it is outdated or its time is unknown
     */
    static Duration remainingTtl(Instant fetchedAt, Instant now, Duration snapshotTtl) {
        if (fetchedAt == null) {
            return Duration.ZERO;
        }

        Duration remaining = Duration.between(now, fetchedAt.plus(snapshotTtl));

        return remaining.isNegative() ? Duration.ZERO : remaining;
    }

    private static String key(String code) {
        return KEY_PREFIX + normalize(code);
    }
}
