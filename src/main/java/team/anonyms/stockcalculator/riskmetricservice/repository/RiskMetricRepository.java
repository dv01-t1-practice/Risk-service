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

    /**
     * Deletes the risk metrics with their calculation results, which reference them
     */
    public void deleteWithResults(List<RiskMetric> riskMetricsToDelete) {
        if (riskMetricsToDelete.isEmpty()) {
            return;
        }

        List<UUID> ids = riskMetricsToDelete.stream().map(RiskMetric::getId).toList();

        // Results are deleted at once, so they are gone before the risk metrics are deleted on flush
        getEntityManager()
                .createQuery("delete from Dv01CalculationResult r where r.riskMetricCalculationResultId in :ids")
                .setParameter("ids", ids)
                .executeUpdate();
        getEntityManager()
                .createQuery("delete from RiskMetricCalculationResult r where r.riskMetricId in :ids")
                .setParameter("ids", ids)
                .executeUpdate();

        // Removed through the persistence context, which holds them: a bulk delete would leave them there, referencing
        // a hypothetical trade deleted later in the transaction
        riskMetricsToDelete.forEach(this::delete);
    }

    public void deleteAllByHypotheticalTrade(HypotheticalTrade hypotheticalTrade) {
        deleteWithResults(findAllRiskMetricsByHypotheticalTrade(hypotheticalTrade));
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
