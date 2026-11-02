package team.anonyms.stockcalculator.riskmetricservice.service;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.persistence.EntityNotFoundException;
import jakarta.transaction.Transactional;
import lombok.RequiredArgsConstructor;
import team.anonyms.stockcalculator.riskmetricservice.dto.PaginationData;
import team.anonyms.stockcalculator.riskmetricservice.dto.service.scenario.ScenarioServiceDto;
import team.anonyms.stockcalculator.riskmetricservice.dto.service.scenario.ScenarioToCreateServiceDto;
import team.anonyms.stockcalculator.riskmetricservice.dto.service.scenario.ScenarioToUpdateServiceDto;
import team.anonyms.stockcalculator.riskmetricservice.entity.HypotheticalTrade;
import team.anonyms.stockcalculator.riskmetricservice.entity.Scenario;
import team.anonyms.stockcalculator.riskmetricservice.exception.EntityAlreadyExistsException;
import team.anonyms.stockcalculator.riskmetricservice.exception.IdorException;
import team.anonyms.stockcalculator.riskmetricservice.repository.HypotheticalTradeRepository;
import team.anonyms.stockcalculator.riskmetricservice.repository.ScenarioRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

@RequiredArgsConstructor
@ApplicationScoped
public class ScenarioService {
    private final ScenarioRepository scenarioRepository;
    private final HypotheticalTradeRepository hypotheticalTradeRepository;

    /**
     * Validates user, requested access to a scenario on IDOR.
     *
     * @param userId ID of a user sent a request.
     * @param scenarioId ID of a scenario an access is requested to.
     *
     * @return scenario entity if scenario is found and user doesn't make IDOR.
     *
     * @throws EntityNotFoundException if scenario is not found.
     * @throws IdorException if user makes IDOR.
     */
    public Scenario validateUserOnIdorAndReturnScenario(UUID userId, UUID scenarioId) {
        Scenario scenario = scenarioRepository.findById(scenarioId);

        if (scenario == null) {
            throw new EntityNotFoundException("Scenario is not found; id=" + scenarioId);
        }

        if (!scenario.getOwnerId().equals(userId)) {
            throw new IdorException(
                    "IDOR is occurred. User with id=" + userId +
                            " requested access to a scenario which belongs only to the other user; ownerId="
                            + scenario.getOwnerId() + "; scenarioId=" + scenarioId
            );
        }

        return scenario;
    }

    public void validateUserOnIdor(UUID userId, Scenario scenario) {
        if (!scenario.getOwnerId().equals(userId)) {
            throw new IdorException(
                    "IDOR is occurred. User with id=" + userId +
                            " requested access to a scenario which belongs only to the other user; ownerId="
                            + scenario.getOwnerId() + "; scenarioId=" + scenario.getOwnerId()
            );
        }
    }


    public List<ScenarioServiceDto> getPaginatedScenarios(UUID ownerId, PaginationData paginationData) {
        return scenarioRepository.findPaginatedScenariosByOwnerId(ownerId, paginationData.pageIndex(), paginationData.pageSize())
                .stream().map(
                        scenario -> new ScenarioServiceDto(
                                scenario.getId(),
                                scenario.getName(),
                                scenario.getStatus(),
                                scenario.getUpdatedAt()
                        )
                ).toList();
    }

    @Transactional
    public void createScenario(ScenarioToCreateServiceDto dto) {
        Optional<Scenario> scenarioOptional = scenarioRepository.findScenarioByNameAndOwnerId(dto.name(), dto.ownerId());
        if (scenarioOptional.isPresent()) {
            throw new EntityAlreadyExistsException(
                    "Scenario with that name already exists; name=" + dto.name() + "; ownerId=" + dto.ownerId()
            );
        }

        Scenario scenarioCreated = Scenario.builder()
                .name(dto.name())
                .ownerId(dto.ownerId())
                .status(Scenario.ScenarioStatus.CREATED)
                .build();

        scenarioRepository.persist(scenarioCreated);

        if (dto.hypotheticalTrades() != null) {
            hypotheticalTradeRepository.persist(
                    dto.hypotheticalTrades().stream().map(
                            (ht) -> HypotheticalTrade.builder()
                                    .scenario(scenarioCreated)
                                    .isin(ht.isin())
                                    .positionSize(ht.positionSize())
                                    .build()
                    )
            );
        }
    }

    @Transactional
    public void updateScenario(ScenarioToUpdateServiceDto dto) {
        Scenario scenarioToUpdate = validateUserOnIdorAndReturnScenario(dto.ownerId(), dto.scenarioId());

        scenarioToUpdate.setName(dto.name());
        scenarioRepository.persist(scenarioToUpdate);
    }

    @Transactional
    public void deleteScenario(UUID userId, UUID scenarioId) {
        scenarioRepository.delete(validateUserOnIdorAndReturnScenario(userId, scenarioId));
    }
}
