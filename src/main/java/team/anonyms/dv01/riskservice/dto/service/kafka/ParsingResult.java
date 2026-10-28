package team.anonyms.dv01.riskservice.dto.service.kafka;

import team.anonyms.dv01.riskservice.dto.service.instrumentdetails.Calculatable;

import java.math.BigDecimal;

public record ParsingResult (
        String isin,
        String instrumentType,
        String name,
        BigDecimal nominalPrice,
        BigDecimal cleanPrice,
        Calculatable instrumentDetails
) {
}
