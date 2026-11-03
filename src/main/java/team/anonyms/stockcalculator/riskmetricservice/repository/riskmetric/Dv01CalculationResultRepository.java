package team.anonyms.stockcalculator.riskmetricservice.repository.riskmetric;

import io.quarkus.hibernate.orm.panache.PanacheRepositoryBase;
import jakarta.enterprise.context.ApplicationScoped;
import team.anonyms.stockcalculator.riskmetricservice.entity.riskmetric.Dv01CalculationResult;

import java.util.UUID;

@ApplicationScoped
public class Dv01CalculationResultRepository implements PanacheRepositoryBase<Dv01CalculationResult, UUID> {
}
