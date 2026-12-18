package team.anonyms.stockcalculator.riskmetricservice.dto.service.instrumentdetails;

import io.quarkus.runtime.annotations.RegisterForReflection;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

/**
 * Pure MOEX data of a bond sent by the parsing service
 *
 * @param faceCurrency currency of face value, clean price and coupons, with its rate to ruble
 * @param settlementCurrency currency of accrued interest, with its rate to ruble. It differs from the face currency
 *                           e.g. for CNY bonds settled in rubles.
 * @param faceValue outstanding face value of one bond on the settle date
 * @param cleanPrice percent of face value
 * @param accruedInterest one bond, in settlement currency
 * @param effectiveYield percent, annual compounding; {@code null} if MOEX has not calculated it at the price
 * @param durationDays Macaulay duration, days; {@code null} if MOEX has not calculated it at the price
 * @param yieldDate date yield and duration are calculated to: maturity or the nearest offer
 * @param cashFlows payments after the settle date
 */
@RegisterForReflection
public record BondDetails(
        LocalDate tradeDate,
        LocalDate settleDate,
        LocalDate maturityDate,
        LocalDate offerDate,
        CurrencyRate faceCurrency,
        CurrencyRate settlementCurrency,
        BigDecimal faceValue,
        BigDecimal initialFaceValue,
        Integer lotSize,
        BigDecimal cleanPrice,
        String priceSource,
        BigDecimal accruedInterest,
        BigDecimal effectiveYield,
        Integer durationDays,
        LocalDate yieldDate,
        String yieldDateType,
        String couponType,
        Integer couponFrequency,
        Integer couponPeriodDays,
        BigDecimal couponValue,
        BigDecimal couponPercent,
        LocalDate nextCouponDate,
        List<CashFlow> cashFlows
) {
    /**
     * @param rateToRub rubles for one unit of the currency; 1 for RUB
     */
    @RegisterForReflection
    public record CurrencyRate(
            String currency,
            BigDecimal rateToRub,
            UUID currencySnapshotId,
            String source,
            Instant relevantAt
    ) {
    }

    /**
     * @param type COUPON, AMORTIZATION or OFFER
     * @param amount one bond, in face currency; {@code null} if not known yet (e.g. future coupons of a floater)
     * @param ratePercent coupon rate (percent per annum) for coupons, percent of face value for amortizations and offers
     */
    @RegisterForReflection
    public record CashFlow(
            String type,
            LocalDate paymentDate,
            LocalDate startDate,
            BigDecimal faceValue,
            BigDecimal amount,
            BigDecimal ratePercent
    ) {
    }
}
