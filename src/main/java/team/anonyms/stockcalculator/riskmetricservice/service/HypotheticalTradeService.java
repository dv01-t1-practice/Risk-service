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
import team.anonyms.stockcalculator.riskmetricservice.repository.ScenarioRepository;

import java.util.List;
import java.util.UUID;

@RequiredArgsConstructor
@ApplicationScoped
public class HypotheticalTradeService {
    private final ScenarioService scenarioService;
    private final HypotheticalTradeRepository hypotheticalTradeRepository;
    private final ScenarioRepository scenarioRepository;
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
                        riskMetricRepository.findAllRiskMetricsByHypotheticalTrade(hypotheticalTrade).stream().map(RiskMetric::getType).toList()
                )
        ).toList();
    }

    @Transactional
    public void createHypotheticalTrade(UUID userId, UUID scenarioId, HypotheticalTradeToCreateServiceDto dto) {
        HypotheticalTrade hypotheticalTrade = HypotheticalTrade.builder()
                .scenario(scenarioService.validateUserOnIdorAndReturnScenario(userId, scenarioId))
                .isin(dto.isin())
                .positionSize(dto.positionSize())
                .build();

        hypotheticalTradeRepository.persist(hypotheticalTrade);

        // TODO: fix NPE
        dto.riskMetrics().forEach(
                riskMetric -> riskMetricRepository.persist(
                        RiskMetric.builder()
                                .hypotheticalTrade(hypotheticalTrade)
                                .type(riskMetric)
                                .build()
                )
        );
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

        if (!dto.isin().equals(hypotheticalTradeToUpdate.getIsin()) ||
                !dto.positionSize().equals(hypotheticalTradeToUpdate.getPositionSize())) {
            scenario.setStatus(Scenario.ScenarioStatus.CREATED);
        }

        hypotheticalTradeToUpdate.setIsin(dto.isin());
        hypotheticalTradeToUpdate.setPositionSize(dto.positionSize());

        hypotheticalTradeRepository.persist(hypotheticalTradeToUpdate);
        scenarioRepository.persist(scenario);
    }

    @Transactional
    public void deleteHypotheticalTrade(UUID userId, UUID hypotheticalTradeId) {
        HypotheticalTrade hypotheticalTradeToDelete = hypotheticalTradeRepository.findById(hypotheticalTradeId);

        if (hypotheticalTradeToDelete == null) {
            throw new EntityNotFoundException("HypotheticalTrade is not found; id=" + hypotheticalTradeId);
        }

        scenarioService.validateUserOnIdorAndReturnScenario(userId, hypotheticalTradeToDelete.getScenario().getId());

        hypotheticalTradeRepository.delete(hypotheticalTradeToDelete);
    }
}
