package team.anonyms.stockcalculator.riskmetricservice.service.calculator;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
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

    @Test
    void emptyScheduleUsesPublishedDurationAndSinglePaymentConvexity() {
        BondDetails input = copy(bond(List.of(), null, null), BigDecimal.ZERO, 365, null);
        BondRiskFigures result = BondAnalytics.calculate(input, 1);

        assertClose(990, result.fairValueInRubles(), 1e-9);
        assertClose(1, result.modifiedDuration(), 1e-9);
        assertClose(2, result.convexity(), 1e-9);
        assertClose(-0.0989901, result.dv01(), 1e-6);
    }

    @Test
    void singlePaymentConvexityDiscountsBothYearsAtThePublishedYield() {
        BondDetails input = copy(bond(List.of(), null, null), BigDecimal.valueOf(25), 730, null);
        BondRiskFigures result = BondAnalytics.calculate(input, 1);

        assertClose(1.6, result.modifiedDuration(), 1e-9);
        assertClose(3.84, result.convexity(), 1e-9);
        assertClose(-0.158381, result.dv01(), 1e-6);
    }

    @Test
    void offerAfterMaturityCannotExtendThePaymentSchedule() {
        LocalDate maturity = SETTLE_DATE.plusDays(365);
        BondDetails input = bond(List.of(
                cashFlow("AMORTIZATION", maturity, "1000", null),
                cashFlow("OFFER", maturity.plusDays(30), null, "105")
        ), maturity.plusDays(5), null);

        assertEquals(List.of(new BondAnalytics.Flow(365, 1000)), BondAnalytics.projectCashFlows(input, 0.1));
    }

    @Test
    void zeroDurationIsReconstructedFromOnlyFuturePayments() {
        BondDetails input = bond(List.of(
                cashFlow("COUPON", SETTLE_DATE.minusDays(1), "50", null),
                cashFlow("COUPON", SETTLE_DATE, "50", null),
                cashFlow("COUPON", null, "50", null),
                cashFlow("AMORTIZATION", SETTLE_DATE.plusDays(365), null, "100")
        ), null, null);

        assertEquals(List.of(new BondAnalytics.Flow(365, 1000)), BondAnalytics.projectCashFlows(input, 0.0));
        assertClose(365, BondAnalytics.calculate(copy(input, BigDecimal.ZERO, 0, null), 1)
                .macaulayDurationDays(), 1e-9);
    }

    @Test
    void negativeHundredPercentYieldAndMissingCashFlowsAreRejected() {
        BondDetails empty = bond(List.of(), null, null);
        var error = assertThrowsExactly(IllegalArgumentException.class,
                () -> BondAnalytics.calculate(copy(empty, BigDecimal.valueOf(-100), 365, null), 1));
        assertTrue(error.getMessage().contains("Yield must be greater than -100%"));
        assertThrows(IllegalArgumentException.class, () -> BondAnalytics.solveYield(List.of(), 100));
        assertThrows(IllegalArgumentException.class, () -> BondAnalytics.macaulayDurationDays(List.of(), 0));
        assertThrows(IllegalArgumentException.class,
                () -> BondAnalytics.convexity(List.of(new BondAnalytics.Flow(365, 0)), 0));
    }

    @Test
    void yieldSolverAcceptsBothEndpointsAndRejectsPricesOutsideTheInterval() {
        var flows = List.of(new BondAnalytics.Flow(365, 101));
        double upperPrice = BondAnalytics.presentValue(flows, -0.99);
        double lowerPrice = BondAnalytics.presentValue(flows, 100);

        assertEquals(-0.99, BondAnalytics.solveYield(flows, upperPrice), 1e-10);
        assertEquals(100, BondAnalytics.solveYield(flows, lowerPrice), 1e-10);
        assertThrows(IllegalArgumentException.class, () -> BondAnalytics.solveYield(flows, upperPrice + 1));
        assertThrows(IllegalArgumentException.class, () -> BondAnalytics.solveYield(flows, lowerPrice / 2));
    }

    @Test
    void offerRedeemsOnlyRemainingPrincipalAndIgnoresLaterCoupons() {
        LocalDate offer = SETTLE_DATE.plusDays(90);
        BondDetails input = bond(List.of(
                cashFlow("AMORTIZATION", SETTLE_DATE.plusDays(30), "200", null),
                cashFlow("OFFER", offer, null, "105"),
                cashFlow("OFFER", offer.plusDays(1), null, "120"),
                cashFlow("AMORTIZATION", offer.plusDays(30), null, "80"),
                cashFlow("COUPON", offer.plusDays(60), "50", "15")
        ), offer, null);

        assertEquals(List.of(new BondAnalytics.Flow(30, 200), new BondAnalytics.Flow(90, 840)),
                BondAnalytics.projectCashFlows(input, 0.15));
    }

    @Test
    void uncertainCouponsUseKnownRateOrYieldAndActualPeriod() {
        var unknown = cashFlow("COUPON", SETTLE_DATE.plusDays(91), null, null);
        var fallback = BondAnalytics.projectCashFlows(bond(List.of(unknown), null, BigDecimal.ZERO), 0.1);
        assertEquals(100 * 91 / 365.0, fallback.getFirst().amount(), 1e-10);

        var previous = cashFlow("COUPON", SETTLE_DATE.plusDays(10), "3", "12");
        BondDetails input = bond(List.of(previous, unknown), null, BigDecimal.valueOf(8));
        assertEquals(120 * 91 / 365.0, BondAnalytics.projectCashFlows(input, 0.1).getLast().amount(), 1e-10);

        ObjectNode details = OBJECT_MAPPER.valueToTree(input);
        details.remove("couponPeriodDays");
        var inferred = OBJECT_MAPPER.convertValue(details, BondDetails.class);
        assertEquals(120 * 81 / 365.0, BondAnalytics.projectCashFlows(inferred, 0.1).getLast().amount(), 1e-10);
    }

    @Test
    void rejectsIncompleteSnapshotBeforeCalculation() {
        for (String field : List.of("settleDate", "faceValue", "cleanPrice", "faceCurrency", "settlementCurrency")) {
            ObjectNode json = OBJECT_MAPPER.valueToTree(fixture("SU26238RMFS4"));
            json.remove(field);
            BondDetails input = OBJECT_MAPPER.convertValue(json, BondDetails.class);
            IllegalArgumentException error = assertThrows(IllegalArgumentException.class,
                    () -> BondAnalytics.calculate(input, 1));
            assertTrue(error.getMessage().contains(field));
        }
    }

    @Test
    void zeroAndNegativeExchangeRatesAreInvalid() {
        for (int rate : List.of(0, -1)) {
            ObjectNode json = OBJECT_MAPPER.valueToTree(fixture("SU26238RMFS4"));
            ((ObjectNode) json.get("faceCurrency")).put("rateToRub", rate);
            var input = OBJECT_MAPPER.convertValue(json, BondDetails.class);
            assertThrows(IllegalArgumentException.class, () -> BondAnalytics.calculate(input, 1));
        }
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
