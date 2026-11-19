package team.anonyms.stockcalculator.riskmetricservice.service;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.persistence.EntityNotFoundException;
import jakarta.transaction.Transactional;
import lombok.RequiredArgsConstructor;
import team.anonyms.stockcalculator.riskmetricservice.dto.service.calculatedriskmetric.Dv01CalculationResultDto;
import team.anonyms.stockcalculator.riskmetricservice.dto.service.calculatedriskmetric.RiskMetricCalculationResultServiceDto;
import team.anonyms.stockcalculator.riskmetricservice.dto.service.calculatedriskmetric.RiskMetricResultDetails;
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
import java.util.Optional;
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

        if (hypotheticalTrade == null) {
            throw new EntityNotFoundException("HypotheticalTrade is not found; id=" + hypotheticalTradeId);
        }

        scenarioService.validateUserOnIdor(userId, hypotheticalTrade.getScenario());

        // TODO: fix N+1 problem
        return riskMetricRepository.findAllRiskMetricsByHypotheticalTrade(hypotheticalTrade).stream()
                .map(this::findResult)
                .flatMap(Optional::stream)
                .toList();
    }

    /**
     * @return nothing until the risk metric is calculated, or if its instrument could not be parsed
     */
    private Optional<HypotheticalTradeResultServiceDto> findResult(RiskMetric riskMetric) {
        RiskMetricCalculationResult riskMetricCalculationResult = riskMetricCalculationResultRepository
                .findById(riskMetric.getId());

        if (riskMetricCalculationResult == null) {
            return Optional.empty();
        }

        RiskMetricResultDetails riskMetricResultDetails = switch (riskMetric.getType()) {
            case DV01 -> {
                // Saved with the result in one transaction, so it is missing only if the data is broken
                Dv01CalculationResult dv01CalculationResult = dv01CalculationResultRepository.findById(
                        riskMetricCalculationResult.getRiskMetricId()
                );

                yield dv01CalculationResult == null ? null : new Dv01CalculationResultDto(
                        dv01CalculationResult.getFairValueInRubles(),
                        dv01CalculationResult.getAppliedConvexity(),
                        dv01CalculationResult.getAppliedModifiedDuration()
                );
            }
        };

        return Optional.of(new HypotheticalTradeResultServiceDto(
                riskMetricCalculationResult.getInstrumentSnapshotId(),
                riskMetricCalculationResult.getCalculatedAt(),
                new RiskMetricCalculationResultServiceDto(
                        riskMetric.getType(),
                        riskMetricCalculationResult.getCalculatedRiskMetric(),
                        riskMetricResultDetails
                )
        ));
    }

    @Transactional
    public ScenarioResultServiceDto getAllResultsByScenarioId(UUID userId, UUID scenarioId) {
        Scenario scenario = scenarioService.validateUserOnIdorAndReturnScenario(userId, scenarioId);
        List<HypotheticalTradeServiceDto> hypotheticalTradeServiceDtos = hypotheticalTradeService
                .getAllHypotheticalTradesByScenarioId(userId, scenarioId);

        List<ScenarioResultServiceDto.RiskMetricResultsForHypotheticalTradeServiceDto> serviceTradeResults = new
                ArrayList<>();

        // Statuses are returned with the results: without them a FAILED trade looks the same as one still PARSING
        hypotheticalTradeServiceDtos.forEach(
                hypotheticalTrade -> serviceTradeResults.add(
                        new ScenarioResultServiceDto.RiskMetricResultsForHypotheticalTradeServiceDto(
                                hypotheticalTrade.id(),
                                hypotheticalTrade.calculationStatus(),
                                hypotheticalTrade.calculationError(),
                                getAllResultsByHypotheticalTradeId(userId, hypotheticalTrade.id())
                        )
                )
        );

        return new ScenarioResultServiceDto(scenarioId, scenario.getStatus(), serviceTradeResults);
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
