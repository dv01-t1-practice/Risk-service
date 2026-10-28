package team.anonyms.dv01.riskservice.dto.service.kafka;

import team.anonyms.dv01.riskservice.dto.service.instrumentdetails.Calculatable;
import team.anonyms.dv01.riskservice.entity.HypotheticalTrade;

import java.math.BigDecimal;
import java.util.UUID;

public record ParsingResult (
        UUID scenarioId,
        HypotheticalTrade.RiskMetricType riskMetric,
        String isin,
        String instrumentType,
        String name,
        BigDecimal nominalPrice,
        BigDecimal cleanPrice,
        Calculatable instrumentDetails
) {
}
