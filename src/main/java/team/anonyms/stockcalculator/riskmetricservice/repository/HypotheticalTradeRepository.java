package team.anonyms.stockcalculator.riskmetricservice.repository;

import io.quarkus.hibernate.orm.panache.PanacheRepositoryBase;
import jakarta.enterprise.context.ApplicationScoped;
import team.anonyms.stockcalculator.riskmetricservice.entity.HypotheticalTrade;
import team.anonyms.stockcalculator.riskmetricservice.entity.Scenario;

import java.util.List;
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
}
