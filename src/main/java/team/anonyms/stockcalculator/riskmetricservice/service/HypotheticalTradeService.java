package team.anonyms.stockcalculator.riskmetricservice.service;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.persistence.EntityNotFoundException;
import jakarta.transaction.Transactional;
import lombok.RequiredArgsConstructor;
import team.anonyms.stockcalculator.riskmetricservice.dto.service.hypotheticaltrade.HypotheticalTradeServiceDto;
import team.anonyms.stockcalculator.riskmetricservice.dto.service.hypotheticaltrade.HypotheticalTradeToCreateServiceDto;
import team.anonyms.stockcalculator.riskmetricservice.dto.service.hypotheticaltrade.HypotheticalTradeToUpdateServiceDto;
import team.anonyms.stockcalculator.riskmetricservice.entity.HypotheticalTrade;
import team.anonyms.stockcalculator.riskmetricservice.entity.RiskMetric;
import team.anonyms.stockcalculator.riskmetricservice.entity.Scenario;
import team.anonyms.stockcalculator.riskmetricservice.repository.HypotheticalTradeRepository;
import team.anonyms.stockcalculator.riskmetricservice.repository.RiskMetricRepository;
import team.anonyms.stockcalculator.riskmetricservice.validation.Isin;

import java.util.List;
import java.util.Objects;
import java.util.UUID;

@RequiredArgsConstructor
@ApplicationScoped
public class HypotheticalTradeService {
    private final ScenarioService scenarioService;
    private final HypotheticalTradeRepository hypotheticalTradeRepository;
    private final RiskMetricRepository riskMetricRepository;

    @Transactional
    public List<HypotheticalTradeServiceDto> getAllHypotheticalTradesByScenarioId(UUID userId, UUID scenarioId) {
        return hypotheticalTradeRepository.findAllHypotheticalTradesByScenario(
                scenarioService.validateUserOnIdorAndReturnScenario(
                        userId,
                        scenarioId
                )
        ).stream().map(
                hypotheticalTrade -> new HypotheticalTradeServiceDto(
                        hypotheticalTrade.getId(),
                        hypotheticalTrade.getIsin(),
                        hypotheticalTrade.getPositionSize(),
                        riskMetricRepository.findAllRiskMetricsByHypotheticalTrade(hypotheticalTrade).stream().map(RiskMetric::getType).toList(),
                        hypotheticalTrade.getCalculationStatus(),
                        hypotheticalTrade.getCalculationError()
                )
        ).toList();
    }

    @Transactional
    public void createHypotheticalTrade(UUID userId, UUID scenarioId, HypotheticalTradeToCreateServiceDto dto) {
        Scenario scenario = scenarioService.validateUserOnIdorAndReturnScenario(userId, scenarioId);
        scenarioService.lockScenario(scenario);

        HypotheticalTrade hypotheticalTrade = HypotheticalTrade.builder()
                .scenario(scenario)
                .isin(dto.isin())
                .positionSize(dto.positionSize())
                .build();

        hypotheticalTradeRepository.persist(hypotheticalTrade);

        if (dto.riskMetrics() != null) {
            riskMetricRepository.persist(dto.riskMetrics(), hypotheticalTrade);
        }

        // The new trade is not calculated yet
        scenarioService.refreshStatus(scenario);
    }

    @Transactional
    public void updateHypotheticalTrade(HypotheticalTradeToUpdateServiceDto dto) {
        HypotheticalTrade hypotheticalTradeToUpdate = hypotheticalTradeRepository.findById(dto.hypotheticalTradeId());

        if (hypotheticalTradeToUpdate == null) {
            throw new EntityNotFoundException("HypotheticalTrade is not found; id=" + dto.hypotheticalTradeId());
        }

        Scenario scenario = scenarioService.validateUserOnIdorAndReturnScenario(
                dto.ownerId(),
                hypotheticalTradeToUpdate.getScenario().getId()
        );
        scenarioService.lockScenario(scenario);
        // Its calculation status may have been changed before the lock
        hypotheticalTradeRepository.getEntityManager().refresh(hypotheticalTradeToUpdate);

        // Trades created before ISINs were normalized may have them in lower case: it is the same instrument
        if (!Isin.normalize(dto.isin()).equals(Isin.normalize(hypotheticalTradeToUpdate.getIsin())) ||
                !Objects.equals(dto.positionSize(), hypotheticalTradeToUpdate.getPositionSize())) {
            hypotheticalTradeToUpdate.markCreated();
        }

        hypotheticalTradeToUpdate.setIsin(dto.isin());
        hypotheticalTradeToUpdate.setPositionSize(dto.positionSize());

        scenarioService.refreshStatus(scenario);
    }

    @Transactional
    public void deleteHypotheticalTrade(UUID userId, UUID hypotheticalTradeId) {
        HypotheticalTrade hypotheticalTradeToDelete = hypotheticalTradeRepository.findById(hypotheticalTradeId);

        if (hypotheticalTradeToDelete == null) {
            throw new EntityNotFoundException("HypotheticalTrade is not found; id=" + hypotheticalTradeId);
        }

        Scenario scenario = scenarioService.validateUserOnIdorAndReturnScenario(
                userId,
                hypotheticalTradeToDelete.getScenario().getId()
        );
        scenarioService.lockScenario(scenario);

        riskMetricRepository.deleteAllByHypotheticalTrade(hypotheticalTradeToDelete);
        hypotheticalTradeRepository.delete(hypotheticalTradeToDelete);

        // E.g. the scenario is calculated if only the deleted trade has been waiting for parsing
        scenarioService.refreshStatus(scenario);
    }
}
