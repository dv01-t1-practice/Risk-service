package team.anonyms.dv01.riskservice.repository;

import io.quarkus.hibernate.orm.panache.PanacheRepositoryBase;
import jakarta.enterprise.context.ApplicationScoped;
import team.anonyms.dv01.riskservice.entity.CalculatedRiskMetric;
import team.anonyms.dv01.riskservice.entity.HypotheticalTrade;

import java.util.UUID;

@ApplicationScoped
public class CalculatedRiskMetricRepository implements PanacheRepositoryBase<CalculatedRiskMetric, UUID> {
    public CalculatedRiskMetric findCalculatedRiskMetricByHypotheticalTrade(HypotheticalTrade hypotheticalTrade) {
        return find("hypotheticalTrade", hypotheticalTrade).firstResult();
    }
}
