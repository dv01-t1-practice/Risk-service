package team.anonyms.stockcalculator.riskmetricservice.repository;

import io.quarkus.hibernate.orm.panache.PanacheRepositoryBase;
import jakarta.enterprise.context.ApplicationScoped;
import team.anonyms.stockcalculator.riskmetricservice.entity.HypotheticalTrade;
import team.anonyms.stockcalculator.riskmetricservice.entity.Scenario;

import java.time.Instant;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

@ApplicationScoped
public class HypotheticalTradeRepository implements PanacheRepositoryBase<HypotheticalTrade, UUID> {
    // TODO: add pagination
    public List<HypotheticalTrade> findAllHypotheticalTradesByScenario(Scenario scenario) {
        return find("scenario", scenario).list();
    }

    public HypotheticalTrade findByIsinAndScenario(String isin, Scenario scenario) {
        return find("isin = ?1 and scenario = ?2", isin, scenario).firstResult();
    }

    /**
     * Reads the scenario ID without loading the trade, so the scenario can be locked before the trade is read
     */
    public Optional<UUID> findScenarioId(UUID hypotheticalTradeId) {
        return getEntityManager()
                .createQuery("select t.scenario.id from HypotheticalTrade t where t.id = :id", UUID.class)
                .setParameter("id", hypotheticalTradeId)
                .getResultStream()
                .findFirst();
    }

    /**
     * Counts trades of the scenario including changes of the current transaction, which are flushed before the query
     */
    public Map<HypotheticalTrade.CalculationStatus, Long> countByCalculationStatus(Scenario scenario) {
        Map<HypotheticalTrade.CalculationStatus, Long> counts = new EnumMap<>(HypotheticalTrade.CalculationStatus.class);

        getEntityManager()
                .createQuery(
                        "select t.calculationStatus, count(t) from HypotheticalTrade t where t.scenario = :scenario "
                                + "group by t.calculationStatus",
                        Object[].class
                )
                .setParameter("scenario", scenario)
                .getResultStream()
                .forEach(row -> counts.put((HypotheticalTrade.CalculationStatus) row[0], (Long) row[1]));

        return counts;
    }

    public List<UUID> findIdsWaitingForParsingSince(Instant requestedBefore) {
        return getEntityManager()
                .createQuery(
                        "select t.id from HypotheticalTrade t "
                                + "where t.calculationStatus = :status and t.parsingRequestedAt < :requestedBefore",
                        UUID.class
                )
                .setParameter("status", HypotheticalTrade.CalculationStatus.PARSING)
                .setParameter("requestedBefore", requestedBefore)
                .getResultList();
    }
}
