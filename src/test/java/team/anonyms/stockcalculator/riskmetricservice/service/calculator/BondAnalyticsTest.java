package team.anonyms.stockcalculator.riskmetricservice.service.calculator;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import team.anonyms.stockcalculator.riskmetricservice.dto.service.instrumentdetails.BondDetails;

import java.io.IOException;
import java.io.InputStream;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Fixtures are MOEX ISS data recorded on 2026-11-16 in the format the parsing service sends.
 * Expected values are calculated independently of this implementation.
 */
class BondAnalyticsTest {
    private static final ObjectMapper OBJECT_MAPPER = new ObjectMapper().findAndRegisterModules();
    private static final LocalDate SETTLE_DATE = LocalDate.parse("2026-11-17");

    @Test
    void calculatesDv01OfRubleBondFromMoexYieldAndDuration() {
        // OFZ 26238: clean price 51.445%, accrued interest 32.48 RUB, yield 16.2808%, duration 2442 days
        BondRiskFigures figures = BondAnalytics.calculate(fixture("SU26238RMFS4"), 100);

        assertClose(546.93, figures.dirtyPriceInRubles(), 1e-9);
        assertClose(54_693.0, figures.fairValueInRubles(), 1e-9);
        assertClose(5.7536678101, figures.modifiedDuration(), 1e-9);
        assertClose(58.339715224, figures.convexity(), 1e-6);
        assertClose(-31.4525814834, figures.dv01(), 1e-6);
    }

    @Test
    void convertsCleanPriceAndAccruedInterestWithTheirOwnRates() {
        // OFZ in CNY settled in rubles: 10 000 CNY × 97.375% × 12.402 + 3 778.827065 RUB of accrued interest
        BondRiskFigures figures = BondAnalytics.calculate(fixture("RU000A10DQA8"), 100);

        assertClose(124_543.302065, figures.dirtyPriceInRubles(), 1e-6);
        assertClose(12_454_330.2065, figures.fairValueInRubles(), 1e-4);
        assertClose(4.8098675884, figures.modifiedDuration(), 1e-9);
        assertClose(31.4910524051, figures.convexity(), 1e-6);
        assertClose(-5_988.4069197429, figures.dv01(), 1e-4);
    }

    @Test
    void dv01OfShortPositionIsPositive() {
        BondRiskFigures figures = BondAnalytics.calculate(fixture("SU26238RMFS4"), -100);

        assertClose(-54_693.0, figures.fairValueInRubles(), 1e-9);
        assertClose(31.4525814834, figures.dv01(), 1e-6);
    }

    @Test
    void solvesYieldAndDurationIfMoexHasNotPublishedThem() {
        BondDetails withoutYield = copy(fixture("SU26238RMFS4"), null, null, null);

        BondRiskFigures figures = BondAnalytics.calculate(withoutYield, 1);

        // the same yield and duration as MOEX publishes, up to rounding of the published values
        assertClose(0.162808, figures.effectiveYield(), 1e-5);
        assertClose(2442.13, figures.macaulayDurationDays(), 0.05);
        assertClose(
                figures.macaulayDurationDays().doubleValue() / 365 / (1 + figures.effectiveYield().doubleValue()),
                figures.modifiedDuration(),
                1e-9
        );
        // MOEX rounds duration to whole days: 0.13 day is 3e-4 of modified duration
        assertClose(5.7536678101, figures.modifiedDuration(), 5e-4);
    }

    @Test
    void assumesUnknownCouponsEqualToLastKnownRate() {
        List<BondDetails.CashFlow> fixed = quarterlyCoupons(new BigDecimal("16"), true);
        List<BondDetails.CashFlow> floating = quarterlyCoupons(new BigDecimal("16"), false);

        BondRiskFigures fixedFigures = BondAnalytics.calculate(bond(fixed, null, new BigDecimal("16")), 10);
        BondRiskFigures floaterFigures = BondAnalytics.calculate(bond(floating, null, new BigDecimal("16")), 10);

        assertClose(fixedFigures.macaulayDurationDays().doubleValue(), floaterFigures.macaulayDurationDays(), 1e-9);
        assertClose(fixedFigures.convexity().doubleValue(), floaterFigures.convexity(), 1e-9);
        assertClose(fixedFigures.dv01().doubleValue(), floaterFigures.dv01(), 1e-9);
    }

    @Test
    void redeemsOutstandingFaceValueAtOfferDate() {
        LocalDate offerDate = LocalDate.parse("2027-11-17");
        List<BondDetails.CashFlow> toMaturity = new ArrayList<>(semiannualCoupons(LocalDate.parse("2030-11-17")));
        toMaturity.add(cashFlow("AMORTIZATION", LocalDate.parse("2030-11-17"), "1000", "100"));
        toMaturity.add(cashFlow("OFFER", offerDate, null, "100"));

        List<BondDetails.CashFlow> toOffer = new ArrayList<>(semiannualCoupons(offerDate));
        toOffer.add(cashFlow("AMORTIZATION", offerDate, "1000", "100"));

        BondRiskFigures withOffer = BondAnalytics.calculate(bond(toMaturity, offerDate, null), 1);
        BondRiskFigures maturingAtOffer = BondAnalytics.calculate(bond(toOffer, offerDate, null), 1);

        assertClose(maturingAtOffer.macaulayDurationDays().doubleValue(), withOffer.macaulayDurationDays(), 1e-9);
        assertClose(maturingAtOffer.convexity().doubleValue(), withOffer.convexity(), 1e-9);
        assertTrue(withOffer.macaulayDurationDays().doubleValue() < 365);
    }

    @Test
    void requiresRateOfForeignCurrencyToRuble() {
        BondDetails bond = fixture("RU000A10DQA8");
        BondDetails withoutRate = new BondDetails(
                bond.tradeDate(), bond.settleDate(), bond.maturityDate(), bond.offerDate(),
                new BondDetails.CurrencyRate("CNY", null, null, null, null), bond.settlementCurrency(),
                bond.faceValue(), bond.initialFaceValue(), bond.lotSize(), bond.cleanPrice(), bond.priceSource(),
                bond.accruedInterest(), bond.effectiveYield(), bond.durationDays(), bond.yieldDate(),
                bond.yieldDateType(), bond.couponType(), bond.couponFrequency(), bond.couponPeriodDays(),
                bond.couponValue(), bond.couponPercent(), bond.nextCouponDate(), bond.cashFlows()
        );

        assertThrows(IllegalArgumentException.class, () -> BondAnalytics.calculate(withoutRate, 1));
    }

    private static BondDetails bond(List<BondDetails.CashFlow> cashFlows, LocalDate yieldDate, BigDecimal couponPercent) {
        BondDetails.CurrencyRate rub = new BondDetails.CurrencyRate("RUB", BigDecimal.ONE, null, null, null);
        return new BondDetails(
                null, SETTLE_DATE, null, null, rub, rub,
                new BigDecimal("1000"), null, 1, new BigDecimal("98.5"), "LAST",
                new BigDecimal("5"), new BigDecimal("16"), null, yieldDate,
                null, null, null, 91, null, couponPercent, null, cashFlows
        );
    }

    private static List<BondDetails.CashFlow> quarterlyCoupons(BigDecimal ratePercent, boolean known) {
        List<BondDetails.CashFlow> cashFlows = new ArrayList<>();
        LocalDate start = LocalDate.parse("2026-09-23");
        for (int i = 0; i < 8; i++) {
            LocalDate end = start.plusDays(91);
            BigDecimal amount = new BigDecimal(1000 * ratePercent.doubleValue() / 100 * 91 / 365.0);
            cashFlows.add(new BondDetails.CashFlow(
                    "COUPON",
                    end,
                    start,
                    new BigDecimal("1000"),
                    known ? amount : null,
                    known ? ratePercent : null
            ));
            start = end;
        }
        cashFlows.add(cashFlow("AMORTIZATION", start, "1000", "100"));

        return cashFlows;
    }

    private static List<BondDetails.CashFlow> semiannualCoupons(LocalDate until) {
        List<BondDetails.CashFlow> coupons = new ArrayList<>();
        for (LocalDate date = LocalDate.parse("2027-05-17"); !date.isAfter(until); date = date.plusMonths(6)) {
            coupons.add(cashFlow("COUPON", date, "60", "12"));
        }

        return coupons;
    }

    private static BondDetails.CashFlow cashFlow(String type, LocalDate date, String amount, String ratePercent) {
        return new BondDetails.CashFlow(
                type,
                date,
                null,
                new BigDecimal("1000"),
                amount == null ? null : new BigDecimal(amount),
                ratePercent == null ? null : new BigDecimal(ratePercent)
        );
    }

    private static BondDetails copy(
            BondDetails bond,
            BigDecimal effectiveYield,
            Integer durationDays,
            LocalDate yieldDate
    ) {
        return new BondDetails(
                bond.tradeDate(), bond.settleDate(), bond.maturityDate(), bond.offerDate(),
                bond.faceCurrency(), bond.settlementCurrency(), bond.faceValue(), bond.initialFaceValue(),
                bond.lotSize(), bond.cleanPrice(), bond.priceSource(), bond.accruedInterest(), effectiveYield,
                durationDays, yieldDate, bond.yieldDateType(), bond.couponType(), bond.couponFrequency(),
                bond.couponPeriodDays(), bond.couponValue(), bond.couponPercent(), bond.nextCouponDate(),
                bond.cashFlows()
        );
    }

    private static void assertClose(double expected, BigDecimal actual, double tolerance) {
        assertNotNull(actual);
        assertEquals(expected, actual.doubleValue(), tolerance);
    }

    private static BondDetails fixture(String secId) {
        try (InputStream inputStream = BondAnalyticsTest.class.getResourceAsStream("/bond/" + secId + ".json")) {
            return OBJECT_MAPPER.readValue(inputStream, BondDetails.class);
        } catch (IOException e) {
            throw new IllegalStateException("Fixture cannot be read: " + secId, e);
        }
    }
}
