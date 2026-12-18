package team.anonyms.stockcalculator.riskmetricservice.repository;

import io.quarkus.test.TestTransaction;
import io.quarkus.test.junit.QuarkusTest;
import io.quarkus.test.junit.TestProfile;
import jakarta.inject.Inject;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.Test;
import team.anonyms.stockcalculator.riskmetricservice.entity.HypotheticalTrade;
import team.anonyms.stockcalculator.riskmetricservice.entity.RiskMetric;
import team.anonyms.stockcalculator.riskmetricservice.entity.RiskMetricCalculationResult;
import team.anonyms.stockcalculator.riskmetricservice.entity.Scenario;
import team.anonyms.stockcalculator.riskmetricservice.entity.riskmetric.Dv01CalculationResult;
import team.anonyms.stockcalculator.riskmetricservice.repository.riskmetric.Dv01CalculationResultRepository;
import team.anonyms.stockcalculator.riskmetricservice.support.DatabaseTestProfile;

import java.math.BigDecimal;
import java.sql.SQLException;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

@QuarkusTest
@TestProfile(DatabaseTestProfile.class)
class RiskMetricPersistenceIntegrationTest {
    private static final Instant CALCULATED_AT = Instant.parse("2026-12-07T12:00:00Z");

    @Inject RiskMetricRepository riskMetricRepository;
    @Inject RiskMetricCalculationResultRepository resultRepository;
    @Inject Dv01CalculationResultRepository dv01Repository;
    @Inject ScenarioRepository scenarioRepository;
    @Inject HypotheticalTradeRepository tradeRepository;
    @Inject EntityManager entityManager;

    @Test
    @TestTransaction
    void returnsOnlyMetricsOfTheRequestedTrade() {
        Scenario scenario = persistScenario();
        HypotheticalTrade firstTrade = persistTrade(scenario, "FIRST");
        HypotheticalTrade secondTrade = persistTrade(scenario, "SECOND");
        HypotheticalTrade emptyTrade = persistTrade(scenario, "EMPTY");

        List<RiskMetric> created = riskMetricRepository.persist(List.of(RiskMetric.Type.DV01), firstTrade);
        RiskMetric secondMetric = metric(secondTrade);
        riskMetricRepository.persist(secondMetric);
        entityManager.flush();
        entityManager.clear();

        assertEquals(1, created.size());
        assertNotNull(created.getFirst().getId());
        assertEquals(RiskMetric.Type.DV01, created.getFirst().getType());
        assertEquals(List.of(created.getFirst().getId()), idsFor(firstTrade.getId()));
        assertEquals(List.of(secondMetric.getId()), idsFor(secondTrade.getId()));
        assertTrue(idsFor(emptyTrade.getId()).isEmpty());
    }

    @Test
    @TestTransaction
    void rejectsDuplicateTypeForOneTradeButAllowsItForAnother() {
        Scenario scenario = persistScenario();
        HypotheticalTrade firstTrade = persistTrade(scenario, "FIRST");
        HypotheticalTrade secondTrade = persistTrade(scenario, "SECOND");
        riskMetricRepository.persistAndFlush(metric(firstTrade));
        riskMetricRepository.persistAndFlush(metric(secondTrade));

        RuntimeException failure = assertThrows(RuntimeException.class,
                () -> riskMetricRepository.persistAndFlush(metric(firstTrade)));

        assertTrue(hasSqlState(failure, "23505"), "Expected PostgreSQL unique-constraint violation");
    }

    @Test
    @TestTransaction
    void databaseRejectsMetricForNonexistentTrade() {
        RuntimeException failure = assertThrows(RuntimeException.class,
                () -> entityManager.createNativeQuery(
                                "INSERT INTO risk_metric (id, hypothetical_trade_id, type) "
                                        + "VALUES (:id, :tradeId, CAST('DV01' AS risk_metric_type))")
                        .setParameter("id", UUID.randomUUID())
                        .setParameter("tradeId", UUID.randomUUID())
                        .executeUpdate());

        assertTrue(hasSqlState(failure, "23503"), "Expected PostgreSQL foreign-key violation");
    }

    @Test
    @TestTransaction
    void deletesSelectedMetricsWithTheirResultsAndKeepsOthers() {
        Scenario scenario = persistScenario();
        RiskMetric first = metric(persistTrade(scenario, "FIRST"));
        RiskMetric second = metric(persistTrade(scenario, "SECOND"));
        RiskMetric kept = metric(persistTrade(scenario, "KEPT"));
        riskMetricRepository.persistAndFlush(first);
        riskMetricRepository.persistAndFlush(second);
        riskMetricRepository.persistAndFlush(kept);
        persistResult(first);
        persistResult(kept);
        entityManager.flush();
        entityManager.clear();

        // As the services do: the metrics are read, their results are not
        riskMetricRepository.deleteWithResults(List.of(
                riskMetricRepository.findById(first.getId()),
                riskMetricRepository.findById(second.getId())
        ));
        entityManager.flush();
        entityManager.clear();

        assertNull(riskMetricRepository.findById(first.getId()));
        assertNull(resultRepository.findById(first.getId()));
        assertNull(dv01Repository.findById(first.getId()));
        assertNull(riskMetricRepository.findById(second.getId()));
        assertNotNull(riskMetricRepository.findById(kept.getId()));
        assertNotNull(resultRepository.findById(kept.getId()));
        assertNotNull(dv01Repository.findById(kept.getId()));
    }

    @Test
    @TestTransaction
    void deletesAllMetricsOfTradeWithTheirResults() {
        Scenario scenario = persistScenario();
        HypotheticalTrade deleted = persistTrade(scenario, "DELETED");
        HypotheticalTrade kept = persistTrade(scenario, "KEPT");
        RiskMetric deletedMetric = riskMetricRepository.persist(List.of(RiskMetric.Type.DV01), deleted).getFirst();
        RiskMetric keptMetric = riskMetricRepository.persist(List.of(RiskMetric.Type.DV01), kept).getFirst();
        entityManager.flush();
        persistResult(deletedMetric);
        persistResult(keptMetric);
        entityManager.flush();
        entityManager.clear();

        riskMetricRepository.deleteAllByHypotheticalTrade(tradeRepository.findById(deleted.getId()));
        // The trade can be deleted after its metrics: nothing references it any more
        tradeRepository.deleteById(deleted.getId());
        entityManager.flush();
        entityManager.clear();

        assertNull(resultRepository.findById(deletedMetric.getId()));
        assertNull(riskMetricRepository.findById(deletedMetric.getId()));
        assertNull(tradeRepository.findById(deleted.getId()));
        assertEquals(List.of(keptMetric.getId()), idsFor(kept.getId()));
        assertNotNull(resultRepository.findById(keptMetric.getId()));
    }

    @Test
    @TestTransaction
    void persistsAndUpdatesCalculationWithSharedIds() {
        RiskMetric metric = metric(persistTrade(persistScenario(), "BOND"));
        riskMetricRepository.persistAndFlush(metric);
        UUID snapshotId = UUID.randomUUID();
        RiskMetricCalculationResult result = RiskMetricCalculationResult.builder()
                .riskMetric(metric)
                .instrumentSnapshotId(snapshotId)
                .calculatedRiskMetric(new BigDecimal("12.34"))
                .calculatedAt(CALCULATED_AT)
                .build();
        resultRepository.persist(result);
        dv01Repository.persist(Dv01CalculationResult.builder()
                .riskMetricCalculationResult(result)
                .fairValueInRubles(new BigDecimal("1000.50"))
                .appliedConvexity(new BigDecimal("0.05"))
                .appliedModifiedDuration(new BigDecimal("-0.01"))
                .build());
        entityManager.flush();
        entityManager.clear();

        RiskMetricCalculationResult stored = resultRepository.findById(metric.getId());
        Dv01CalculationResult details = dv01Repository.findById(metric.getId());
        assertNotNull(stored);
        assertNotNull(details);
        assertEquals(metric.getId(), stored.getRiskMetricId());
        assertEquals(metric.getId(), stored.getRiskMetric().getId());
        assertEquals(metric.getId(), details.getRiskMetricCalculationResultId());
        assertEquals(metric.getId(), details.getRiskMetricCalculationResult().getRiskMetricId());
        assertEquals(snapshotId, stored.getInstrumentSnapshotId());
        assertNotNull(stored.getCalculatedAt());
        assertDecimal("12.34", stored.getCalculatedRiskMetric());
        assertDecimal("1000.50", details.getFairValueInRubles());
        assertDecimal("0.05", details.getAppliedConvexity());
        assertDecimal("-0.01", details.getAppliedModifiedDuration());

        UUID newerSnapshotId = UUID.randomUUID();
        stored.setInstrumentSnapshotId(newerSnapshotId);
        stored.setCalculatedRiskMetric(new BigDecimal("25.75"));
        details.setFairValueInRubles(new BigDecimal("2000.25"));
        entityManager.flush();
        entityManager.clear();

        assertEquals(newerSnapshotId, resultRepository.findById(metric.getId()).getInstrumentSnapshotId());
        assertDecimal("25.75", resultRepository.findById(metric.getId()).getCalculatedRiskMetric());
        assertDecimal("2000.25", dv01Repository.findById(metric.getId()).getFairValueInRubles());
        assertEquals(1, resultRepository.count());
        assertEquals(1, dv01Repository.count());
    }

    private Scenario persistScenario() {
        Scenario scenario = Scenario.builder()
                .ownerId(UUID.randomUUID())
                .name("Scenario " + UUID.randomUUID())
                .status(Scenario.ScenarioStatus.CREATED)
                .build();
        scenarioRepository.persistAndFlush(scenario);
        return scenario;
    }

    private HypotheticalTrade persistTrade(Scenario scenario, String isin) {
        HypotheticalTrade trade = HypotheticalTrade.builder()
                .scenario(scenario)
                .isin(isin)
                .positionSize(120)
                .build();
        tradeRepository.persistAndFlush(trade);
        return trade;
    }

    /**
     * Saves a DV01 result of the metric, which has to be persisted already
     */
    private void persistResult(RiskMetric metric) {
        RiskMetricCalculationResult result = RiskMetricCalculationResult.builder()
                .riskMetric(metric)
                .instrumentSnapshotId(UUID.randomUUID())
                .calculatedRiskMetric(new BigDecimal("-0.63"))
                .calculatedAt(CALCULATED_AT)
                .build();
        resultRepository.persist(result);
        dv01Repository.persist(Dv01CalculationResult.builder()
                .riskMetricCalculationResult(result)
                .fairValueInRubles(new BigDecimal("1093.86"))
                .appliedConvexity(new BigDecimal("58.34"))
                .appliedModifiedDuration(new BigDecimal("5.75"))
                .build());
    }

    private List<UUID> idsFor(UUID tradeId) {
        return riskMetricRepository.findAllRiskMetricsByHypotheticalTrade(tradeRepository.findById(tradeId))
                .stream().map(RiskMetric::getId).toList();
    }

    private static RiskMetric metric(HypotheticalTrade trade) {
        return RiskMetric.builder().hypotheticalTrade(trade).type(RiskMetric.Type.DV01).build();
    }

    private static void assertDecimal(String expected, BigDecimal actual) {
        assertEquals(0, new BigDecimal(expected).compareTo(actual));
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
