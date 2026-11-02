package team.anonyms.stockcalculator.riskmetricservice.dto.service.instrumentdetails;

import io.quarkus.runtime.annotations.RegisterForReflection;

import java.math.BigDecimal;

@RegisterForReflection
public record BondDetails(
        String couponType,
        String paymentPeriod,
        BigDecimal couponIncomePerPeriod,
        BigDecimal accruedCouponIncome,
        BigDecimal modifiedDuration,
        BigDecimal convexity
) {
}
