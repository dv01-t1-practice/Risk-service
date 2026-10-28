package team.anonyms.dv01.riskservice.service;

import com.fasterxml.jackson.databind.json.JsonMapper;
import jakarta.enterprise.context.ApplicationScoped;
import lombok.RequiredArgsConstructor;
import team.anonyms.dv01.riskservice.dto.service.instrumentdetails.BondDetails;
import team.anonyms.dv01.riskservice.dto.service.kafka.ParsingResult;
import team.anonyms.dv01.riskservice.repository.CalculatedRiskMetricRepository;

import java.math.BigDecimal;

@RequiredArgsConstructor
@ApplicationScoped
public class CalculatedRiskMetricService {
    private final CalculatedRiskMetricRepository calculatedRiskMetricRepository;
    private final JsonMapper jsonMapper;

    private record BondData(
            String isin,
            String instrumentType,
            String name,
            BigDecimal nominalPrice,
            BigDecimal cleanPrice,
            String couponType,
            String paymentPeriod,
            BigDecimal couponIncomePerPeriod,
            BigDecimal modifiedDuration,
            BigDecimal convexity
    ) {}

    public void calculateRiskMetric(ParsingResult parsingResult) {
        switch (parsingResult.instrumentType()) {
            case "BOND" -> {
                BondDetails bondDetails = jsonMapper.convertValue(parsingResult.instrumentDetails(), BondDetails.class);

                calculateRiskMetricForBond(
                        new BondData(
                                parsingResult.isin(),
                                parsingResult.instrumentType(),
                                parsingResult.name(),
                                parsingResult.nominalPrice(),
                                parsingResult.cleanPrice(),
                                bondDetails.couponType(),
                                bondDetails.paymentPeriod(),
                                bondDetails.couponIncomePerPeriod(),
                                bondDetails.modifiedDuration(),
                                bondDetails.convexity()
                        )
                );
            }
        }
    }

    private void calculateRiskMetricForBond(BondData bondData) {
        // CurrentFairValue(Bond) × (−DurationMod(Bond) × 1 + 1/2 × Convexity(Bond) × 1;
    }
}
