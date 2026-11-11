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
