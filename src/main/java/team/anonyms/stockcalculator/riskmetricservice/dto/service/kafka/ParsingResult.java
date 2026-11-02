package team.anonyms.stockcalculator.riskmetricservice.dto.service.kafka;

import com.fasterxml.jackson.databind.JsonNode;
import io.quarkus.runtime.annotations.RegisterForReflection;
import team.anonyms.stockcalculator.riskmetricservice.entity.RiskMetric;

import java.math.BigDecimal;
import java.util.UUID;

@RegisterForReflection
public record ParsingResult (
        UUID scenarioId,
        String isin,
        String instrumentType,
        UUID instrumentSnapshotId,
        RiskMetric.Type riskMetric,
        BigDecimal nominalPrice,
        BigDecimal cleanPrice,
        String nominalCurrency,
        BigDecimal currencyRateToRub,
        JsonNode instrumentDetails
) {
}
