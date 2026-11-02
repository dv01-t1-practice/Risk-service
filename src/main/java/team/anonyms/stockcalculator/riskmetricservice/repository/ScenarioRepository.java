package team.anonyms.stockcalculator.riskmetricservice.repository;

import io.quarkus.hibernate.orm.panache.PanacheRepositoryBase;
import io.quarkus.panache.common.Page;
import io.quarkus.panache.common.Sort;
import jakarta.enterprise.context.ApplicationScoped;
import team.anonyms.stockcalculator.riskmetricservice.entity.Scenario;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

@ApplicationScoped
public class ScenarioRepository implements PanacheRepositoryBase<Scenario, UUID> {
    public Optional<Scenario> findScenarioByNameAndOwnerId(String name, UUID ownerId) {
        return find("name = ?1 and ownerId = ?2", name, ownerId).firstResultOptional();
    }

    public List<Scenario> findPaginatedScenariosByOwnerId(UUID ownerId, int pageIndex, int pageSize) {
        return find("ownerId", Sort.by("updatedAt", Sort.Direction.Descending), ownerId)
                .page(Page.of(pageIndex, pageSize))
                .list();
    }
}
