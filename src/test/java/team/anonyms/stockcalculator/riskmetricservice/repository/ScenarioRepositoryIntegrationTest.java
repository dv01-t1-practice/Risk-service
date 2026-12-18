package team.anonyms.stockcalculator.riskmetricservice.repository;

import io.quarkus.test.TestTransaction;
import io.quarkus.test.junit.QuarkusTest;
import io.quarkus.test.junit.TestProfile;
import jakarta.inject.Inject;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.Test;
import team.anonyms.stockcalculator.riskmetricservice.entity.Scenario;
import team.anonyms.stockcalculator.riskmetricservice.support.DatabaseTestProfile;

import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

@QuarkusTest
@TestProfile(DatabaseTestProfile.class)
class ScenarioRepositoryIntegrationTest {
    @Inject
    ScenarioRepository scenarioRepository;

    @Inject
    EntityManager entityManager;

    @Test
    @TestTransaction
    void findsScenarioOnlyForMatchingNameAndOwner() {
        UUID ownerId = UUID.randomUUID();
        UUID otherOwnerId = UUID.randomUUID();
        Scenario owned = scenario(ownerId, "Same name", Scenario.ScenarioStatus.CALCULATED);
        Scenario other = scenario(otherOwnerId, "Same name", Scenario.ScenarioStatus.CREATED);
        scenarioRepository.persistAndFlush(owned);
        scenarioRepository.persistAndFlush(other);
        entityManager.clear();

        Optional<Scenario> result = scenarioRepository.findScenarioByNameAndOwnerId("Same name", ownerId);

        assertTrue(result.isPresent());
        Scenario found = result.orElseThrow();
        assertNotNull(found.getId());
        assertEquals(owned.getId(), found.getId());
        assertEquals(ownerId, found.getOwnerId());
        assertEquals("Same name", found.getName());
        assertEquals(Scenario.ScenarioStatus.CALCULATED, found.getStatus());
        assertNotNull(found.getUpdatedAt());
        assertEquals(other.getId(),
                scenarioRepository.findScenarioByNameAndOwnerId("Same name", otherOwnerId)
                        .orElseThrow().getId());
        assertFalse(scenarioRepository.findScenarioByNameAndOwnerId("Missing", ownerId).isPresent());
        assertFalse(scenarioRepository.findScenarioByNameAndOwnerId("Same name", UUID.randomUUID()).isPresent());
    }

    @Test
    @TestTransaction
    void pagesOnlyOwnersScenariosFromNewestToOldest() {
        UUID ownerId = UUID.randomUUID();
        Scenario oldest = scenario(ownerId, "Oldest", Scenario.ScenarioStatus.CREATED);
        Scenario middle = scenario(ownerId, "Middle", Scenario.ScenarioStatus.PARSING);
        Scenario newest = scenario(ownerId, "Newest", Scenario.ScenarioStatus.CALCULATED);
        Scenario anotherOwners = scenario(UUID.randomUUID(), "Another owner's", Scenario.ScenarioStatus.CREATED);
        scenarioRepository.persistAndFlush(oldest);
        scenarioRepository.persistAndFlush(middle);
        scenarioRepository.persistAndFlush(newest);
        scenarioRepository.persistAndFlush(anotherOwners);
        setUpdatedAt(oldest.getId(), Instant.parse("2026-01-01T00:00:00Z"));
        setUpdatedAt(middle.getId(), Instant.parse("2026-01-02T00:00:00Z"));
        setUpdatedAt(newest.getId(), Instant.parse("2026-01-03T00:00:00Z"));
        setUpdatedAt(anotherOwners.getId(), Instant.parse("2026-01-04T00:00:00Z"));
        entityManager.clear();

        assertEquals(List.of(newest.getId(), middle.getId()),
                ids(scenarioRepository.findPaginatedScenariosByOwnerId(ownerId, 0, 2)));
        assertEquals(List.of(oldest.getId()),
                ids(scenarioRepository.findPaginatedScenariosByOwnerId(ownerId, 1, 2)));
        assertTrue(scenarioRepository.findPaginatedScenariosByOwnerId(ownerId, 2, 2).isEmpty());
        assertTrue(scenarioRepository.findPaginatedScenariosByOwnerId(UUID.randomUUID(), 0, 2).isEmpty());
    }

    @Test
    @TestTransaction
    void databaseRejectsDuplicateNameForSameOwner() {
        UUID ownerId = UUID.randomUUID();
        scenarioRepository.persistAndFlush(scenario(ownerId, "Duplicate", Scenario.ScenarioStatus.CREATED));

        RuntimeException failure = assertThrows(RuntimeException.class,
                () -> scenarioRepository.persistAndFlush(
                        scenario(ownerId, "Duplicate", Scenario.ScenarioStatus.CALCULATED)));

        assertTrue(hasSqlState(failure, "23505"), "Expected PostgreSQL unique-constraint violation");
    }

    private void setUpdatedAt(UUID scenarioId, Instant time) {
        entityManager.createNativeQuery("UPDATE scenario SET updated_at = :time WHERE id = :id")
                .setParameter("time", Timestamp.from(time))
                .setParameter("id", scenarioId)
                .executeUpdate();
    }

    private static Scenario scenario(UUID ownerId, String name, Scenario.ScenarioStatus status) {
        return Scenario.builder()
                .ownerId(ownerId)
                .name(name)
                .status(status)
                .build();
    }

    private static List<UUID> ids(List<Scenario> scenarios) {
        return scenarios.stream().map(Scenario::getId).toList();
    }

    private static boolean hasSqlState(Throwable failure, String sqlState) {
        for (Throwable cause = failure; cause != null; cause = cause.getCause()) {
            if (cause instanceof SQLException sqlException && sqlState.equals(sqlException.getSQLState())) {
                return true;
            }
        }
        return false;
    }

}
