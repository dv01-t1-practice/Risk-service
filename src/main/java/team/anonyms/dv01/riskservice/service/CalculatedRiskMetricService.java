package team.anonyms.dv01.riskservice.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.transaction.Transactional;
import lombok.RequiredArgsConstructor;
import team.anonyms.dv01.riskservice.dto.service.instrumentdetails.BondDetails;
import team.anonyms.dv01.riskservice.dto.service.kafka.ParsingResult;
import team.anonyms.dv01.riskservice.entity.CalculatedRiskMetric;
import team.anonyms.dv01.riskservice.entity.HypotheticalTrade;
import team.anonyms.dv01.riskservice.repository.CalculatedRiskMetricRepository;
import team.anonyms.dv01.riskservice.repository.HypotheticalTradeRepository;
import team.anonyms.dv01.riskservice.repository.ScenarioRepository;

import java.math.BigDecimal;
import java.math.RoundingMode;

@RequiredArgsConstructor
@ApplicationScoped
public class CalculatedRiskMetricService {
    private final ScenarioRepository scenarioRepository;
    private final HypotheticalTradeRepository hypotheticalTradeRepository;
    private final CalculatedRiskMetricRepository calculatedRiskMetricRepository;
    private final ObjectMapper objectMapper;

    @Transactional
    public void calculateRiskMetric(ParsingResult parsingResult) {
        switch (parsingResult.instrumentType()) {
            case "BOND" -> calculateRiskMetricForBond(parsingResult);
        }
    }

    private void calculateRiskMetricForBond(ParsingResult parsingResult) {
        HypotheticalTrade hypotheticalTrade = hypotheticalTradeRepository.findByScenarioAndIsinAndRiskMetric(
                scenarioRepository.findById(parsingResult.scenarioId()),
                parsingResult.isin(),
                parsingResult.riskMetric()
        );

        switch (parsingResult.riskMetric()) {
            case HypotheticalTrade.RiskMetricType.DV01 -> calculateDv01ForBond(hypotheticalTrade, parsingResult);
        }
    }

    // TODO: refactor
    private void calculateDv01ForBond(HypotheticalTrade hypotheticalTrade, ParsingResult parsingResult) {
        BondDetails bondDetails = objectMapper.convertValue(parsingResult.instrumentDetails(), BondDetails.class);

        BigDecimal pDirty = parsingResult.nominalPrice().multiply(parsingResult.cleanPrice()).divide(new BigDecimal(100), RoundingMode.HALF_UP)
                .add(bondDetails.accruedCouponIncome());

        BigDecimal currentFairValue = hypotheticalTrade.getPositionSize().multiply(pDirty);
        BigDecimal firstBp = new BigDecimal("0.0001");
        BigDecimal appliedDuration = bondDetails.modifiedDuration().negate().multiply(firstBp);
        BigDecimal firstBpSquared = firstBp.multiply(firstBp);
        BigDecimal appliedConvexity = new BigDecimal("0.5").multiply(bondDetails.convexity()).multiply(firstBpSquared);

        calculatedRiskMetricRepository.persist(
                CalculatedRiskMetric.builder()
                        .hypotheticalTrade(hypotheticalTrade)
                        .instrumentName(parsingResult.name())
                        .currentFairValueRubles(currentFairValue)
                        .appliedConvexity(appliedConvexity)
                        .calculatedRiskMetric(currentFairValue.multiply(appliedDuration.add(appliedConvexity)))
                        .build()
        );
    }
}
