package team.anonyms.dv01.riskservice.service;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.transaction.Transactional;
import lombok.RequiredArgsConstructor;
import team.anonyms.dv01.riskservice.dto.service.calculatedriskmetric.Dv01CalculationResultDto;
import team.anonyms.dv01.riskservice.dto.service.calculatedriskmetric.RiskMetricCalculationResultServiceDto;
import team.anonyms.dv01.riskservice.dto.service.hypotheticaltrade.HypotheticalTradeResultServiceDto;
import team.anonyms.dv01.riskservice.dto.service.riskmetric.RiskMetricServiceDto;
import team.anonyms.dv01.riskservice.entity.HypotheticalTrade;
import team.anonyms.dv01.riskservice.entity.RiskMetric;
import team.anonyms.dv01.riskservice.entity.RiskMetricCalculationResult;
import team.anonyms.dv01.riskservice.entity.details.Dv01CalculationResultDetail;
import team.anonyms.dv01.riskservice.repository.Dv01CalculationResultDetailRepository;
import team.anonyms.dv01.riskservice.repository.HypotheticalTradeRepository;
import team.anonyms.dv01.riskservice.repository.RiskMetricCalculationResultRepository;
import team.anonyms.dv01.riskservice.repository.RiskMetricRepository;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

@RequiredArgsConstructor
@ApplicationScoped
public class RiskMetricService {
    private final ScenarioService scenarioService;
    private final RiskMetricRepository riskMetricRepository;
    private final RiskMetricCalculationResultRepository riskMetricCalculationResultRepository;
    private final Dv01CalculationResultDetailRepository dv01CalculationResultDetailRepository;
    private final HypotheticalTradeRepository hypotheticalTradeRepository;

    @Transactional
    public List<HypotheticalTradeResultServiceDto> getAllResultsByHypotheticalTradeId(
            UUID userId,
            UUID hypotheticalTradeId
    ) {
        HypotheticalTrade hypotheticalTrade = hypotheticalTradeRepository.findById(hypotheticalTradeId);

        scenarioService.validateUserOnIdor(userId, hypotheticalTrade.getScenario());

        List<RiskMetric> riskMetrics = riskMetricRepository.findAllRiskMetricsByHypotheticalTrade(hypotheticalTrade);
        return riskMetrics.stream().map(
                riskMetric -> {
                    RiskMetricCalculationResult riskMetricCalculationResult =  riskMetricCalculationResultRepository
                            .findById(riskMetric.getId());

                    // TODO: fix N+1 problem
                    RiskMetricCalculationResultServiceDto dto = switch (riskMetric.getType()) {
                        case DV01 -> {
                            Dv01CalculationResultDetail dv01Dto = dv01CalculationResultDetailRepository.findById(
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
    public List<RiskMetricServiceDto> updateRiskMetricsByHypotheticalTradeId(
            UUID userId,
            UUID hypotheticalTradeId,
            List<RiskMetric.Type> riskMetricsToUpdate
    ) {
        HypotheticalTrade hypotheticalTrade = hypotheticalTradeRepository.findById(hypotheticalTradeId);
        scenarioService.validateUserOnIdor(userId, hypotheticalTrade.getScenario());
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

        riskMetricRepository.delete(riskMetricsToDelete);
        List<RiskMetric> riskMetricsCreated = riskMetricRepository.persist(riskMetricsToCreate, hypotheticalTrade);

        riskMetricsAlreadyExisted.addAll(riskMetricsCreated);

        return riskMetricsAlreadyExisted.stream().map(
                riskMetric -> new RiskMetricServiceDto(riskMetric.getId(), riskMetric.getType())
        ).toList();
    }
}
