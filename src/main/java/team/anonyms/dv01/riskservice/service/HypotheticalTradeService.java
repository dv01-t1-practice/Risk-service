package team.anonyms.dv01.riskservice.service;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.persistence.EntityNotFoundException;
import jakarta.transaction.Transactional;
import lombok.RequiredArgsConstructor;
import team.anonyms.dv01.riskservice.dto.service.calculatedriskmetric.CalculatedRiskMetricServiceDto;
import team.anonyms.dv01.riskservice.dto.service.hypotheticaltrade.HypotheticalTradeResultServiceDto;
import team.anonyms.dv01.riskservice.dto.service.hypotheticaltrade.HypotheticalTradeServiceDto;
import team.anonyms.dv01.riskservice.dto.service.hypotheticaltrade.HypotheticalTradeToCreateServiceDto;
import team.anonyms.dv01.riskservice.dto.service.hypotheticaltrade.HypotheticalTradeToUpdateServiceDto;
import team.anonyms.dv01.riskservice.entity.CalculatedRiskMetric;
import team.anonyms.dv01.riskservice.entity.HypotheticalTrade;
import team.anonyms.dv01.riskservice.entity.Scenario;
import team.anonyms.dv01.riskservice.repository.CalculatedRiskMetricRepository;
import team.anonyms.dv01.riskservice.repository.HypotheticalTradeRepository;
import team.anonyms.dv01.riskservice.repository.ScenarioRepository;

import java.util.List;
import java.util.UUID;

@RequiredArgsConstructor
@ApplicationScoped
public class HypotheticalTradeService {
    private final ScenarioService scenarioService;
    private final HypotheticalTradeRepository hypotheticalTradeRepository;
    private final ScenarioRepository scenarioRepository;
    private final CalculatedRiskMetricRepository calculatedRiskMetricRepository;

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
                        hypotheticalTrade.getRiskMetric()
                )
        ).toList();
    }

    @Transactional
    public List<HypotheticalTradeResultServiceDto> getAllHypotheticalTradeResultsByScenarioId(UUID userId, UUID scenarioId) {
        // TODO: fix N+1 problem
        return hypotheticalTradeRepository.findAllHypotheticalTradesByScenario(
                scenarioService.validateUserOnIdorAndReturnScenario(
                        userId,
                        scenarioId
                )
        ).stream().map(
                hypotheticalTrade -> {
                    CalculatedRiskMetric calculatedRiskMetric = calculatedRiskMetricRepository
                            .findCalculatedRiskMetricByHypotheticalTrade(hypotheticalTrade);

                    return new HypotheticalTradeResultServiceDto(
                            hypotheticalTrade.getId(),
                            calculatedRiskMetric.getInstrumentName(),
                            hypotheticalTrade.getIsin(),
                            hypotheticalTrade.getPositionSize(),
                            hypotheticalTrade.getRiskMetric(),
                            hypotheticalTrade.getCalculatedAt(),
                            new CalculatedRiskMetricServiceDto(
                                    calculatedRiskMetric.getCurrentFairValueRubles(),
                                    calculatedRiskMetric.getAppliedConvexity(),
                                    calculatedRiskMetric.getCalculatedRiskMetric()
                            )
                    );
                }
                ).toList();
    }

    @Transactional
    public void createHypotheticalTrade(UUID userId, UUID scenarioId, HypotheticalTradeToCreateServiceDto dto) {
        hypotheticalTradeRepository.persist(
                HypotheticalTrade.builder()
                        .scenario(scenarioService.validateUserOnIdorAndReturnScenario(userId, scenarioId))
                        .isin(dto.isin())
                        .positionSize(dto.positionSize())
                        .riskMetric(dto.riskMetric())
                        .build()
        );
    }

    @Transactional
    public void updateHypotheticalTrade(HypotheticalTradeToUpdateServiceDto dto) {
        HypotheticalTrade hypotheticalTradeToUpdate = hypotheticalTradeRepository.findById(dto.hypotheticalTradeId());

        if (hypotheticalTradeToUpdate == null) {
            throw new EntityNotFoundException("HypotheticalTrade is not found; id=" + dto.hypotheticalTradeId());
        }

        Scenario scenario = scenarioService.validateUserOnIdorAndReturnScenario(
                dto.userId(),
                hypotheticalTradeToUpdate.getScenario().getId()
        );

        if (!dto.isin().equals(hypotheticalTradeToUpdate.getIsin()) ||
                !dto.positionSize().equals(hypotheticalTradeToUpdate.getPositionSize())) {
            scenario.setStatus(Scenario.ScenarioStatus.CREATED);
        }

        hypotheticalTradeToUpdate.setIsin(dto.isin());
        hypotheticalTradeToUpdate.setPositionSize(dto.positionSize());
        hypotheticalTradeToUpdate.setRiskMetric(dto.riskMetric());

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
