package team.anonyms.dv01.riskservice.repository;

import io.quarkus.hibernate.orm.panache.PanacheRepositoryBase;
import jakarta.enterprise.context.ApplicationScoped;
import team.anonyms.dv01.riskservice.entity.details.Dv01CalculationResultDetail;

import java.util.UUID;

@ApplicationScoped
public class Dv01CalculationResultDetailRepository implements PanacheRepositoryBase<Dv01CalculationResultDetail, UUID> {
}
