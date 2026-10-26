package team.anonyms.dv01.riskservice.repository;

import io.quarkus.hibernate.orm.panache.PanacheRepositoryBase;
import jakarta.enterprise.context.ApplicationScoped;
import team.anonyms.dv01.riskservice.entity.HypotheticalTrade;
import team.anonyms.dv01.riskservice.entity.Scenario;

import java.util.List;
import java.util.UUID;

@ApplicationScoped
public class HypotheticalTradeRepository implements PanacheRepositoryBase<HypotheticalTrade, UUID> {
    public List<HypotheticalTrade> findAllHypotheticalTradesByScenario(Scenario scenario) {
        return find("scenario", scenario).list();
    }
}
