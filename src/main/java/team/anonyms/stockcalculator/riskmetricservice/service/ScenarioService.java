package team.anonyms.stockcalculator.riskmetricservice.service;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.persistence.EntityNotFoundException;
import jakarta.persistence.LockModeType;
import jakarta.transaction.Transactional;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import team.anonyms.stockcalculator.riskmetricservice.dto.PaginationData;
import team.anonyms.stockcalculator.riskmetricservice.dto.service.scenario.ScenarioServiceDto;
import team.anonyms.stockcalculator.riskmetricservice.dto.service.scenario.ScenarioToCreateServiceDto;
import team.anonyms.stockcalculator.riskmetricservice.dto.service.scenario.ScenarioToUpdateServiceDto;
import team.anonyms.stockcalculator.riskmetricservice.entity.HypotheticalTrade;
import team.anonyms.stockcalculator.riskmetricservice.entity.Scenario;
import team.anonyms.stockcalculator.riskmetricservice.exception.EntityAlreadyExistsException;
import team.anonyms.stockcalculator.riskmetricservice.exception.IdorException;
import team.anonyms.stockcalculator.riskmetricservice.repository.HypotheticalTradeRepository;
import team.anonyms.stockcalculator.riskmetricservice.repository.RiskMetricRepository;
import team.anonyms.stockcalculator.riskmetricservice.repository.ScenarioRepository;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

@Slf4j
@RequiredArgsConstructor
@ApplicationScoped
public class ScenarioService {
    private final ScenarioRepository scenarioRepository;
    private final HypotheticalTradeRepository hypotheticalTradeRepository;
    private final RiskMetricRepository riskMetricRepository;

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

        validateUserOnIdor(userId, scenario);

        return scenario;
    }

    public void validateUserOnIdor(UUID userId, Scenario scenario) {
        if (!scenario.getOwnerId().equals(userId)) {
            throw new IdorException(
                    "IDOR is occurred. User with id=" + userId +
                            " requested access to a scenario which belongs only to the other user; ownerId="
                            + scenario.getOwnerId() + "; scenarioId=" + scenario.getId()
            );
        }
    }

    /**
     * Locks the scenario until the end of the transaction. Every change of calculation statuses of its trades is made
     * under this lock, so the status of the scenario is derived from the latest statuses of the trades.
     *
     * @throws EntityNotFoundException if scenario is not found.
     */
    public Scenario lockScenario(UUID scenarioId) {
        Scenario scenario = scenarioRepository.findById(scenarioId, LockModeType.PESSIMISTIC_WRITE);

        if (scenario == null) {
            throw new EntityNotFoundException("Scenario is not found; id=" + scenarioId);
        }

        return scenario;
    }

    /**
     * Locks a scenario already read in the transaction and rereads it
     */
    public void lockScenario(Scenario scenario) {
        scenarioRepository.getEntityManager().refresh(scenario, LockModeType.PESSIMISTIC_WRITE);
    }

    /**
     * Sets the status of the scenario by calculation statuses of its trades. The scenario must be locked.
     */
    public void refreshStatus(Scenario scenario) {
        Scenario.ScenarioStatus status = deriveStatus(hypotheticalTradeRepository.countByCalculationStatus(scenario));

        if (scenario.getStatus() != status) {
            log.atInfo()
                    .setMessage("Scenario status is changed")
                    .addKeyValue("scenarioId", scenario.getId())
                    .addKeyValue("from", scenario.getStatus())
                    .addKeyValue("to", status)
                    .log();

            scenario.setStatus(status);
        }
    }

    /**
     * @return PARSING while any trade is PARSING; CALCULATED when every trade is CALCULATED or FAILED; CREATED if some
     * trades are not calculated or there are no trades
     */
    static Scenario.ScenarioStatus deriveStatus(Map<HypotheticalTrade.CalculationStatus, Long> tradesByStatus) {
        if (tradesByStatus.getOrDefault(HypotheticalTrade.CalculationStatus.PARSING, 0L) > 0) {
            return Scenario.ScenarioStatus.PARSING;
        }

        long trades = tradesByStatus.values().stream().mapToLong(Long::longValue).sum();
        if (trades == 0 || tradesByStatus.getOrDefault(HypotheticalTrade.CalculationStatus.CREATED, 0L) > 0) {
            return Scenario.ScenarioStatus.CREATED;
        }

        return Scenario.ScenarioStatus.CALCULATED;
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
            dto.hypotheticalTrades().forEach(hypotheticalTradeToCreate -> {
                HypotheticalTrade hypotheticalTrade = HypotheticalTrade.builder()
                        .scenario(scenarioCreated)
                        .isin(hypotheticalTradeToCreate.isin())
                        .positionSize(hypotheticalTradeToCreate.positionSize())
                        .build();

                hypotheticalTradeRepository.persist(hypotheticalTrade);

                if (hypotheticalTradeToCreate.riskMetrics() != null) {
                    riskMetricRepository.persist(hypotheticalTradeToCreate.riskMetrics(), hypotheticalTrade);
                }
            });
        }
    }

    @Transactional
    public void updateScenario(ScenarioToUpdateServiceDto dto) {
        Scenario scenarioToUpdate = validateUserOnIdorAndReturnScenario(dto.ownerId(), dto.scenarioId());

        // Names are unique per owner: without the check the database rejects the name with 500
        Optional<Scenario> scenarioWithName = scenarioRepository.findScenarioByNameAndOwnerId(dto.name(), dto.ownerId());
        if (scenarioWithName.isPresent() && !scenarioWithName.get().getId().equals(scenarioToUpdate.getId())) {
            throw new EntityAlreadyExistsException(
                    "Scenario with that name already exists; name=" + dto.name() + "; ownerId=" + dto.ownerId()
            );
        }

        scenarioToUpdate.setName(dto.name());
        scenarioRepository.persist(scenarioToUpdate);
    }

    @Transactional
    public void deleteScenario(UUID userId, UUID scenarioId) {
        Scenario scenario = validateUserOnIdorAndReturnScenario(userId, scenarioId);
        lockScenario(scenario);

        // Trades and their risk metrics reference the scenario
        hypotheticalTradeRepository.findAllHypotheticalTradesByScenario(scenario).forEach(hypotheticalTrade -> {
            riskMetricRepository.deleteAllByHypotheticalTrade(hypotheticalTrade);
            hypotheticalTradeRepository.delete(hypotheticalTrade);
        });

        scenarioRepository.delete(scenario);
    }
}
