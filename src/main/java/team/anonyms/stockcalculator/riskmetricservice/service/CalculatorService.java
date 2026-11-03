package team.anonyms.stockcalculator.riskmetricservice.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.persistence.EntityNotFoundException;
import jakarta.transaction.Transactional;
import lombok.RequiredArgsConstructor;
import team.anonyms.stockcalculator.riskmetricservice.dto.service.instrumentdetails.BondDetails;
import team.anonyms.stockcalculator.riskmetricservice.dto.service.kafka.ParsingResult;
import team.anonyms.stockcalculator.riskmetricservice.entity.HypotheticalTrade;
import team.anonyms.stockcalculator.riskmetricservice.entity.RiskMetric;
import team.anonyms.stockcalculator.riskmetricservice.entity.RiskMetricCalculationResult;
import team.anonyms.stockcalculator.riskmetricservice.entity.riskmetric.Dv01CalculationResult;
import team.anonyms.stockcalculator.riskmetricservice.repository.*;
import team.anonyms.stockcalculator.riskmetricservice.repository.riskmetric.Dv01CalculationResultRepository;

import java.math.BigDecimal;
import java.math.RoundingMode;

@RequiredArgsConstructor
@ApplicationScoped
public class CalculatorService {
    private final RiskMetricCalculationResultRepository riskMetricCalculationResultRepository;
    private final Dv01CalculationResultRepository dv01CalculationResultRepository;
    private final ScenarioRepository scenarioRepository;
    private final HypotheticalTradeRepository hypotheticalTradeRepository;
    private final RiskMetricRepository riskMetricRepository;
    private final ObjectMapper objectMapper;

    @Transactional
    public void calculateRiskMetric(ParsingResult parsingResult) {
        switch (parsingResult.instrumentType()) {
            case "BOND" -> calculateRiskMetricForBond(parsingResult);
            default -> throw new IllegalArgumentException(
                    "This type of stocks is not supported; type=" + parsingResult.instrumentType()
            );
        }
    }

    private void calculateRiskMetricForBond(ParsingResult parsingResult) {
        HypotheticalTrade hypotheticalTrade = hypotheticalTradeRepository.findByIsinAndScenario(
                parsingResult.isin(),
                scenarioRepository.findById(parsingResult.scenarioId())
        );

        switch (parsingResult.riskMetric()) {
            case RiskMetric.Type.DV01 -> calculateDv01ForBond(hypotheticalTrade, parsingResult);
            default -> throw new IllegalArgumentException(
                    "Unknown risk metric type was requested; type=" + parsingResult.riskMetric()
            );
        }
    }

    // TODO: refactor
    private void calculateDv01ForBond(HypotheticalTrade hypotheticalTrade, ParsingResult parsingResult) {
        BondDetails bondDetails = objectMapper.convertValue(parsingResult.instrumentDetails(), BondDetails.class);

        RiskMetric riskMetric = riskMetricRepository.findAllRiskMetricsByHypotheticalTrade(hypotheticalTrade).stream()
                .filter(metric -> metric.getType().equals(RiskMetric.Type.DV01)).findAny().orElseThrow(
                        () -> new EntityNotFoundException("riskMetric is not found; type=DV01")
                );

        BigDecimal pDirty = parsingResult.nominalPrice().multiply(parsingResult.cleanPrice())
                .divide(new BigDecimal(100), RoundingMode.HALF_UP)
                .multiply(parsingResult.currencyRateToRub())
                .add(bondDetails.accruedCouponIncome());

        BigDecimal currentFairValue = new BigDecimal(hypotheticalTrade.getPositionSize()).multiply(pDirty);
        BigDecimal firstBp = new BigDecimal("0.0001");
        BigDecimal appliedDuration = bondDetails.modifiedDuration().negate().multiply(firstBp);
        BigDecimal firstBpSquared = firstBp.multiply(firstBp);
        BigDecimal appliedConvexity = new BigDecimal("0.5").multiply(bondDetails.convexity()).multiply(firstBpSquared);
        BigDecimal dv01 = currentFairValue.multiply(appliedDuration.add(appliedConvexity));

        RiskMetricCalculationResult result = riskMetricCalculationResultRepository.findById(riskMetric.getId());

        if (result == null) {
            RiskMetricCalculationResult riskMetricCalculationResult = RiskMetricCalculationResult.builder()
                    .instrumentSnapshotId(parsingResult.instrumentSnapshotId())
                    .calculatedRiskMetric(dv01)
                    .riskMetric(riskMetric)
                    .build();

            riskMetricCalculationResultRepository.persist(riskMetricCalculationResult);

            dv01CalculationResultRepository.persist(
                    Dv01CalculationResult.builder()
                            .fairValueInRubles(currentFairValue)
                            .appliedConvexity(appliedConvexity)
                            .appliedModifiedDuration(appliedDuration)
                            .riskMetricCalculationResult(riskMetricCalculationResult)
                            .build()
            );

            return;
        }

        result.setInstrumentSnapshotId(parsingResult.instrumentSnapshotId());
        result.setCalculatedRiskMetric(dv01);
        result.setRiskMetric(riskMetric);

        Dv01CalculationResult dv01Result = dv01CalculationResultRepository.findById(
                result.getRiskMetricId()
        );

        dv01Result.setFairValueInRubles(currentFairValue);
        dv01Result.setAppliedConvexity(appliedConvexity);
        dv01Result.setAppliedModifiedDuration(appliedDuration);


        riskMetricCalculationResultRepository.persist(result);
        dv01CalculationResultRepository.persist(dv01Result);
    }
}
