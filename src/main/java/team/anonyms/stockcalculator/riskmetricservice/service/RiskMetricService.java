package team.anonyms.stockcalculator.riskmetricservice.service;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.persistence.EntityNotFoundException;
import jakarta.transaction.Transactional;
import lombok.RequiredArgsConstructor;
import team.anonyms.stockcalculator.riskmetricservice.dto.service.calculatedriskmetric.Dv01CalculationResultDto;
import team.anonyms.stockcalculator.riskmetricservice.dto.service.calculatedriskmetric.RiskMetricCalculationResultServiceDto;
import team.anonyms.stockcalculator.riskmetricservice.dto.service.hypotheticaltrade.HypotheticalTradeResultServiceDto;
import team.anonyms.stockcalculator.riskmetricservice.dto.service.hypotheticaltrade.HypotheticalTradeServiceDto;
import team.anonyms.stockcalculator.riskmetricservice.dto.service.riskmetric.RiskMetricServiceDto;
import team.anonyms.stockcalculator.riskmetricservice.dto.service.scenario.ScenarioResultServiceDto;
import team.anonyms.stockcalculator.riskmetricservice.entity.HypotheticalTrade;
import team.anonyms.stockcalculator.riskmetricservice.entity.RiskMetric;
import team.anonyms.stockcalculator.riskmetricservice.entity.RiskMetricCalculationResult;
import team.anonyms.stockcalculator.riskmetricservice.entity.Scenario;
import team.anonyms.stockcalculator.riskmetricservice.entity.riskmetric.Dv01CalculationResult;
import team.anonyms.stockcalculator.riskmetricservice.repository.riskmetric.Dv01CalculationResultRepository;
import team.anonyms.stockcalculator.riskmetricservice.repository.HypotheticalTradeRepository;
import team.anonyms.stockcalculator.riskmetricservice.repository.RiskMetricCalculationResultRepository;
import team.anonyms.stockcalculator.riskmetricservice.repository.RiskMetricRepository;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

@RequiredArgsConstructor
@ApplicationScoped
public class RiskMetricService {
    private final ScenarioService scenarioService;
    private final HypotheticalTradeService hypotheticalTradeService;
    private final RiskMetricRepository riskMetricRepository;
    private final RiskMetricCalculationResultRepository riskMetricCalculationResultRepository;
    private final Dv01CalculationResultRepository dv01CalculationResultRepository;
    private final HypotheticalTradeRepository hypotheticalTradeRepository;

    @Transactional
    public List<HypotheticalTradeResultServiceDto> getAllResultsByHypotheticalTradeId(
            UUID userId,
            UUID hypotheticalTradeId
    ) {
        HypotheticalTrade hypotheticalTrade = hypotheticalTradeRepository.findById(hypotheticalTradeId);

        scenarioService.validateUserOnIdor(userId, hypotheticalTrade.getScenario());

        List<RiskMetric> riskMetrics = riskMetricRepository.findAllRiskMetricsByHypotheticalTrade(hypotheticalTrade);
        // A metric has no result until it is calculated, or if the instrument could not be parsed
        return riskMetrics.stream()
                .filter(riskMetric -> riskMetricCalculationResultRepository.findById(riskMetric.getId()) != null)
                .map(
                riskMetric -> {
                    RiskMetricCalculationResult riskMetricCalculationResult =  riskMetricCalculationResultRepository
                            .findById(riskMetric.getId());

                    // TODO: fix N+1 problem
                    RiskMetricCalculationResultServiceDto dto = switch (riskMetric.getType()) {
                        case DV01 -> {
                            Dv01CalculationResult dv01Dto = dv01CalculationResultRepository.findById(
                                    riskMetricCalculationResult.getRiskMetricId()
                            );

                            yield new RiskMetricCalculationResultServiceDto(
                                    riskMetric.getType(),
                                    riskMetricCalculationResult.getCalculatedRiskMetric(),
                                    new Dv01CalculationResultDto(
                                            dv01Dto.getFairValueInRubles(),
                                            dv01Dto.getAppliedConvexity(),
                                            dv01Dto.getAppliedModifiedDuration()
                                    )
                            );
                        }
                    };

                    return new HypotheticalTradeResultServiceDto(
                            riskMetricCalculationResult.getInstrumentSnapshotId(),
                            riskMetricCalculationResult.getCalculatedAt(),
                            dto
                    );
                }
        ).toList();
    }

    @Transactional
    public ScenarioResultServiceDto getAllResultsByScenarioId(UUID userId, UUID scenarioId) {
        scenarioService.validateUserOnIdorAndReturnScenario(userId, scenarioId);
        List<HypotheticalTradeServiceDto> hypotheticalTradeServiceDtos = hypotheticalTradeService
                .getAllHypotheticalTradesByScenarioId(userId, scenarioId);

        List<ScenarioResultServiceDto.RiskMetricResultsForHypotheticalTradeServiceDto> serviceTradeResults = new
                ArrayList<>();

        hypotheticalTradeServiceDtos.forEach(
                hypotheticalTrade -> serviceTradeResults.add(
                        new ScenarioResultServiceDto.RiskMetricResultsForHypotheticalTradeServiceDto(
                                hypotheticalTrade.id(),
                                getAllResultsByHypotheticalTradeId(userId, hypotheticalTrade.id())
                        )
                )
        );

        return new ScenarioResultServiceDto(scenarioId, serviceTradeResults);
    }

    @Transactional
    public List<RiskMetricServiceDto> updateRiskMetricsByHypotheticalTradeId(
            UUID userId,
            UUID hypotheticalTradeId,
            List<RiskMetric.Type> riskMetricsToUpdate
    ) {
        HypotheticalTrade hypotheticalTrade = hypotheticalTradeRepository.findById(hypotheticalTradeId);

        if (hypotheticalTrade == null) {
            throw new EntityNotFoundException("HypotheticalTrade is not found; id=" + hypotheticalTradeId);
        }

        Scenario scenario = hypotheticalTrade.getScenario();
        scenarioService.validateUserOnIdor(userId, scenario);
        scenarioService.lockScenario(scenario);
        // Its calculation status may have been changed before the lock
        hypotheticalTradeRepository.getEntityManager().refresh(hypotheticalTrade);

        List<RiskMetric> riskMetrics = riskMetricRepository.findAllRiskMetricsByHypotheticalTrade(hypotheticalTrade);

        List<RiskMetric> riskMetricsAlreadyExisted = new ArrayList<>(
                riskMetrics.stream()
                        .filter(riskMetric -> riskMetricsToUpdate.contains(riskMetric.getType())) // TODO: test .equals later
                        .toList()
        );

        List<RiskMetric> riskMetricsToDelete = riskMetrics
                .stream()
                .filter(riskMetric -> !riskMetricsAlreadyExisted.contains(riskMetric))
                .toList();

        List<RiskMetric.Type> riskMetricsToCreate = riskMetricsToUpdate
                .stream()
                .filter(
                        riskMetric -> !riskMetricsAlreadyExisted
                                .stream()
                                .map(RiskMetric::getType)
                                .toList()
                                .contains(riskMetric)
                )
                .toList();

        riskMetricRepository.deleteWithResults(riskMetricsToDelete);
        List<RiskMetric> riskMetricsCreated = riskMetricRepository.persist(riskMetricsToCreate, hypotheticalTrade);

        if (!riskMetricsCreated.isEmpty()) {
            // New risk metrics are not calculated yet
            hypotheticalTrade.markCreated();
            scenarioService.refreshStatus(scenario);
        }

        riskMetricsAlreadyExisted.addAll(riskMetricsCreated);

        return riskMetricsAlreadyExisted.stream().map(
                riskMetric -> new RiskMetricServiceDto(riskMetric.getId(), riskMetric.getType())
        ).toList();
    }
}
