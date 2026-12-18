package team.anonyms.stockcalculator.riskmetricservice.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.enterprise.context.ApplicationScoped;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import team.anonyms.stockcalculator.riskmetricservice.dto.service.instrumentdetails.BondDetails;
import team.anonyms.stockcalculator.riskmetricservice.dto.service.kafka.ParsingResult;
import team.anonyms.stockcalculator.riskmetricservice.entity.HypotheticalTrade;
import team.anonyms.stockcalculator.riskmetricservice.entity.RiskMetric;
import team.anonyms.stockcalculator.riskmetricservice.entity.RiskMetricCalculationResult;
import team.anonyms.stockcalculator.riskmetricservice.entity.riskmetric.Dv01CalculationResult;
import team.anonyms.stockcalculator.riskmetricservice.repository.RiskMetricCalculationResultRepository;
import team.anonyms.stockcalculator.riskmetricservice.repository.RiskMetricRepository;
import team.anonyms.stockcalculator.riskmetricservice.repository.riskmetric.Dv01CalculationResultRepository;
import team.anonyms.stockcalculator.riskmetricservice.service.calculator.BondAnalytics;
import team.anonyms.stockcalculator.riskmetricservice.service.calculator.BondRiskFigures;

import java.time.Instant;

@Slf4j
@RequiredArgsConstructor
@ApplicationScoped
public class CalculatorService {
    private final RiskMetricCalculationResultRepository riskMetricCalculationResultRepository;
    private final Dv01CalculationResultRepository dv01CalculationResultRepository;
    private final RiskMetricRepository riskMetricRepository;
    private final ObjectMapper objectMapper;

    /**
     * Calculates and saves all risk metrics requested for the hypothetical trade. Must be called in a transaction.
     *
     * @throws RuntimeException if risk metrics cannot be calculated for the instrument, e.g. it is not a bond or has
     * no price; nothing is saved then
     */
    public void calculateRiskMetrics(
            HypotheticalTrade hypotheticalTrade,
            ParsingResult.InstrumentSnapshot instrumentSnapshot
    ) {
        for (RiskMetric riskMetric : riskMetricRepository.findAllRiskMetricsByHypotheticalTrade(hypotheticalTrade)) {
            switch (riskMetric.getType()) {
                case DV01 -> calculateDv01(hypotheticalTrade, riskMetric, instrumentSnapshot);
            }
        }
    }

    private void calculateDv01(
            HypotheticalTrade hypotheticalTrade,
            RiskMetric riskMetric,
            ParsingResult.InstrumentSnapshot instrumentSnapshot
    ) {
        // Calculated before anything is saved
        BondRiskFigures figures = switch (instrumentSnapshot.instrumentType()) {
            case "BOND" -> BondAnalytics.calculate(
                    objectMapper.convertValue(instrumentSnapshot.instrumentDetails(), BondDetails.class),
                    hypotheticalTrade.getPositionSize()
            );
            case null, default -> throw new IllegalArgumentException(
                    "DV01 can be calculated only for bonds; type=" + instrumentSnapshot.instrumentType()
            );
        };

        Instant calculatedAt = Instant.now();

        RiskMetricCalculationResult result = riskMetricCalculationResultRepository.findById(riskMetric.getId());
        if (result == null) {
            result = RiskMetricCalculationResult.builder()
                    .instrumentSnapshotId(instrumentSnapshot.id())
                    .calculatedRiskMetric(figures.dv01())
                    .calculatedAt(calculatedAt)
                    .riskMetric(riskMetric)
                    .build();
            riskMetricCalculationResultRepository.persist(result);
        } else {
            result.setInstrumentSnapshotId(instrumentSnapshot.id());
            result.setCalculatedRiskMetric(figures.dv01());
            result.setCalculatedAt(calculatedAt);
        }

        Dv01CalculationResult dv01Result = dv01CalculationResultRepository.findById(result.getRiskMetricId());
        if (dv01Result == null) {
            dv01CalculationResultRepository.persist(
                    Dv01CalculationResult.builder()
                            .fairValueInRubles(figures.fairValueInRubles())
                            .appliedConvexity(figures.convexity())
                            .appliedModifiedDuration(figures.modifiedDuration())
                            .riskMetricCalculationResult(result)
                            .build()
            );
        } else {
            dv01Result.setFairValueInRubles(figures.fairValueInRubles());
            dv01Result.setAppliedConvexity(figures.convexity());
            dv01Result.setAppliedModifiedDuration(figures.modifiedDuration());
        }

        log.atInfo()
                .setMessage("DV01 is calculated")
                .addKeyValue("hypotheticalTradeId", hypotheticalTrade.getId())
                .addKeyValue("isin", hypotheticalTrade.getIsin())
                .addKeyValue("instrumentSnapshotId", instrumentSnapshot.id())
                .addKeyValue("quantity", hypotheticalTrade.getPositionSize())
                .addKeyValue("fairValueInRubles", figures.fairValueInRubles())
                .addKeyValue("modifiedDuration", figures.modifiedDuration())
                .addKeyValue("convexity", figures.convexity())
                .addKeyValue("dv01", figures.dv01())
                .log();
    }
}
