package team.anonyms.dv01.riskservice.repository;

import io.quarkus.hibernate.orm.panache.PanacheRepositoryBase;
import jakarta.enterprise.context.ApplicationScoped;
import team.anonyms.dv01.riskservice.entity.RiskMetricCalculationResult;

import java.util.UUID;

@ApplicationScoped
public class RiskMetricCalculationResultRepository implements PanacheRepositoryBase<RiskMetricCalculationResult, UUID> {
}
