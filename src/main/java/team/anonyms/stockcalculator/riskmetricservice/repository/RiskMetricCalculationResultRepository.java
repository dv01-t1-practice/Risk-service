package team.anonyms.stockcalculator.riskmetricservice.repository;

import io.quarkus.hibernate.orm.panache.PanacheRepositoryBase;
import jakarta.enterprise.context.ApplicationScoped;
import team.anonyms.stockcalculator.riskmetricservice.entity.RiskMetricCalculationResult;

import java.util.UUID;

@ApplicationScoped
public class RiskMetricCalculationResultRepository implements PanacheRepositoryBase<RiskMetricCalculationResult, UUID> {
}
