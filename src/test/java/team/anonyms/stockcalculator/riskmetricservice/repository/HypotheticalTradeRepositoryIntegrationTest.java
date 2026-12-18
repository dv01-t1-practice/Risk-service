package team.anonyms.stockcalculator.riskmetricservice.repository;

import io.quarkus.test.TestTransaction;
import io.quarkus.test.junit.QuarkusTest;
import io.quarkus.test.junit.TestProfile;
import jakarta.inject.Inject;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.Test;
import team.anonyms.stockcalculator.riskmetricservice.entity.HypotheticalTrade;
import team.anonyms.stockcalculator.riskmetricservice.entity.Scenario;
import team.anonyms.stockcalculator.riskmetricservice.support.DatabaseTestProfile;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

@QuarkusTest
@TestProfile(DatabaseTestProfile.class)
class HypotheticalTradeRepositoryIntegrationTest {
    @Inject ScenarioRepository scenarioRepository;
    @Inject HypotheticalTradeRepository tradeRepository;
    @Inject EntityManager entityManager;

    @Test
    @TestTransaction
    void listsOnlyTradesOfRequestedScenario() {
        Scenario requested = scenario();
        Scenario another = scenario();
        scenarioRepository.persistAndFlush(requested);
        scenarioRepository.persistAndFlush(another);
        HypotheticalTrade first = trade(requested, "FIRST");
        HypotheticalTrade second = trade(requested, "SECOND");
        HypotheticalTrade excluded = trade(another, "THIRD");
        tradeRepository.persistAndFlush(first);
        tradeRepository.persistAndFlush(second);
        tradeRepository.persistAndFlush(excluded);
        entityManager.clear();

        Set<UUID> returnedIds = tradeRepository.findAllHypotheticalTradesByScenario(
                scenarioRepository.findById(requested.getId()))
                .stream().map(HypotheticalTrade::getId).collect(Collectors.toSet());

        assertEquals(Set.of(first.getId(), second.getId()), returnedIds);
        assertEquals(Set.of(excluded.getId()),
                tradeRepository.findAllHypotheticalTradesByScenario(scenarioRepository.findById(another.getId()))
                        .stream().map(HypotheticalTrade::getId).collect(Collectors.toSet()));
    }

    @Test
    @TestTransaction
    void findsTradeByBothIsinAndScenario() {
        Scenario requested = scenario();
        Scenario another = scenario();
        Scenario empty = scenario();
        scenarioRepository.persistAndFlush(requested);
        scenarioRepository.persistAndFlush(another);
        scenarioRepository.persistAndFlush(empty);
        HypotheticalTrade expected = trade(requested, "SAME-ISIN");
        HypotheticalTrade otherOwnersTrade = trade(another, "SAME-ISIN");
        tradeRepository.persistAndFlush(expected);
        tradeRepository.persistAndFlush(otherOwnersTrade);
        entityManager.clear();

        Scenario storedRequested = scenarioRepository.findById(requested.getId());
        assertEquals(expected.getId(),
                tradeRepository.findByIsinAndScenario("SAME-ISIN", storedRequested).getId());
        assertEquals(otherOwnersTrade.getId(),
                tradeRepository.findByIsinAndScenario("SAME-ISIN", scenarioRepository.findById(another.getId()))
                        .getId());
        assertNull(tradeRepository.findByIsinAndScenario("UNKNOWN", storedRequested));
        assertNull(tradeRepository.findByIsinAndScenario("SAME-ISIN", scenarioRepository.findById(empty.getId())));
    }

    @Test
    @TestTransaction
    void countsTradesOfScenarioByCalculationStatus() {
        Scenario requested = scenario();
        Scenario another = scenario();
        scenarioRepository.persistAndFlush(requested);
        scenarioRepository.persistAndFlush(another);
        HypotheticalTrade parsing = trade(requested, "PARSING");
        parsing.markParsingRequested(Instant.now());
        HypotheticalTrade failed = trade(requested, "FAILED");
        failed.markFailed("Instrument is not found on MOEX");
        HypotheticalTrade anotherFailed = trade(requested, "ANOTHER-FAILED");
        anotherFailed.markFailed("Instrument is not found on MOEX");
        tradeRepository.persist(trade(requested, "CREATED"));
        tradeRepository.persist(parsing);
        tradeRepository.persist(failed);
        tradeRepository.persist(anotherFailed);
        tradeRepository.persist(trade(another, "OF-ANOTHER-SCENARIO"));

        // Changes of the transaction are flushed before the query, so they are counted
        assertEquals(Map.of(
                HypotheticalTrade.CalculationStatus.CREATED, 1L,
                HypotheticalTrade.CalculationStatus.PARSING, 1L,
                HypotheticalTrade.CalculationStatus.FAILED, 2L
        ), tradeRepository.countByCalculationStatus(requested));
    }

    @Test
    @TestTransaction
    void findsTradesWaitingForParsingSinceGivenTime() {
        Scenario scenario = scenario();
        scenarioRepository.persistAndFlush(scenario);
        Instant requestedBefore = Instant.parse("2026-12-07T12:00:00Z");
        HypotheticalTrade timedOut = trade(scenario, "TIMED-OUT");
        timedOut.markParsingRequested(requestedBefore.minusSeconds(1));
        HypotheticalTrade waiting = trade(scenario, "WAITING");
        waiting.markParsingRequested(requestedBefore.plusSeconds(1));
        HypotheticalTrade answered = trade(scenario, "ANSWERED");
        answered.markParsingRequested(requestedBefore.minusSeconds(60));
        answered.markFailed("Instrument is not found on MOEX");
        tradeRepository.persist(timedOut);
        tradeRepository.persist(waiting);
        tradeRepository.persist(answered);
        tradeRepository.persist(trade(scenario, "NOT-REQUESTED"));

        assertEquals(List.of(timedOut.getId()), tradeRepository.findIdsWaitingForParsingSince(requestedBefore));
    }

    @Test
    @TestTransaction
    void readsScenarioIdOfTrade() {
        Scenario scenario = scenario();
        scenarioRepository.persistAndFlush(scenario);
        HypotheticalTrade trade = trade(scenario, "TRADE");
        tradeRepository.persistAndFlush(trade);
        entityManager.clear();

        assertEquals(Optional.of(scenario.getId()), tradeRepository.findScenarioId(trade.getId()));
        assertEquals(Optional.empty(), tradeRepository.findScenarioId(UUID.randomUUID()));
    }

    private static Scenario scenario() {
        return Scenario.builder()
                .ownerId(UUID.randomUUID())
                .name("Scenario " + UUID.randomUUID())
                .status(Scenario.ScenarioStatus.CREATED)
                .build();
    }

    private static HypotheticalTrade trade(Scenario scenario, String isin) {
        return HypotheticalTrade.builder().scenario(scenario).isin(isin).positionSize(10).build();
    }
}
