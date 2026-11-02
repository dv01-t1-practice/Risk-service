package team.anonyms.stockcalculator.riskmetricservice.repository;

import io.quarkus.hibernate.orm.panache.PanacheRepositoryBase;
import jakarta.enterprise.context.ApplicationScoped;
import team.anonyms.stockcalculator.riskmetricservice.entity.HypotheticalTrade;
import team.anonyms.stockcalculator.riskmetricservice.entity.RiskMetric;

import java.util.List;
import java.util.UUID;

@ApplicationScoped
public class RiskMetricRepository implements PanacheRepositoryBase<RiskMetric, UUID> {
    public List<RiskMetric> findAllRiskMetricsByHypotheticalTrade(HypotheticalTrade hypotheticalTrade) {
        return find("hypotheticalTrade", hypotheticalTrade).list();
    }

    public void delete(List<RiskMetric> riskMetricsToDelete) {
        // TODO: fix N+1 problem
        riskMetricsToDelete.forEach(this::delete);
    }

    public List<RiskMetric> persist(
            List<RiskMetric.Type> riskMetricTypesToCreate,
            HypotheticalTrade hypotheticalTrade
    ) {
        List<RiskMetric> riskMetricsCreated = riskMetricTypesToCreate.
                stream()
                .map(
                        riskMetricType -> RiskMetric.builder()
                                .hypotheticalTrade(hypotheticalTrade)
                                .type(riskMetricType)
                                .build()
                )
                .toList();

        persist(riskMetricsCreated);
        return riskMetricsCreated;
    }
}
