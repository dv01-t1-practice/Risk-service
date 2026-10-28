package team.anonyms.dv01.riskservice.dto.service.instrumentdetails;

import java.math.BigDecimal;

public record BondDetails(
        String couponType,
        String paymentPeriod,
        BigDecimal couponIncomePerPeriod,
        BigDecimal accruedCouponIncome,
        BigDecimal modifiedDuration,
        BigDecimal convexity
) implements Calculatable {
}
