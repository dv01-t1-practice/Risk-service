package team.anonyms.stockcalculator.riskmetricservice.service.calculator;

import team.anonyms.stockcalculator.riskmetricservice.dto.service.instrumentdetails.BondDetails;

import java.math.BigDecimal;
import java.math.MathContext;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;

/**
 * DV01 of a bond position:
 * <pre>
 * P_dirty = N × P_clean / 100 × FX_face + AI × FX_settlement
 * CurrentFairValue_RUB = Q × P_dirty
 * DV01 = CurrentFairValue_RUB × (−D_mod × 0.0001 + ½ × C × 0.0001²)
 * </pre>
 * Accrued interest (AI) is published by MOEX in the settlement currency, which may differ from the face currency:
 * e.g. CNY bonds settled in rubles. So each part of the price is converted with its own rate.
 * <p>
 * MOEX calculates effective yield Y with annual compounding: {@code P = Σ CF_i / (1 + Y)^(t_i / 365)}, where t_i is
 * the number of days from the settle date to payment i, and Macaulay duration D in days. For this yield the exact
 * modified duration is {@code D_mod = D / 365 / (1 + Y)} (coupon frequency is not involved), and convexity is
 * {@code C = Σ τ_i (τ_i + 1) CF_i (1 + Y)^(−τ_i) / (PV × (1 + Y)²)}, τ_i = t_i / 365.
 * <p>
 * Yield and duration published by MOEX are used as is. If MOEX has not published them, yield is solved from the
 * dirty price and duration is calculated from the cash flows by the same formulas.
 */
public final class BondAnalytics {
    public static final double ONE_BASIS_POINT = 0.0001;

    private static final double DAYS_IN_YEAR = 365.0;
    private static final BigDecimal ONE_HUNDRED = BigDecimal.valueOf(100);
    private static final MathContext MONEY = MathContext.DECIMAL64;
    private static final MathContext FIGURE = new MathContext(12);
    private static final int MONEY_SCALE = 6;

    private static final String COUPON = "COUPON";
    private static final String AMORTIZATION = "AMORTIZATION";
    private static final String OFFER = "OFFER";

    /**
     * Payment in face currency, {@code days} after the settle date
     */
    record Flow(long days, double amount) {
    }

    private BondAnalytics() {
    }

    /**
     * @param quantity number of bonds; negative for a short position
     * @throws IllegalArgumentException if the snapshot has too little data for the calculation
     */
    public static BondRiskFigures calculate(BondDetails bond, long quantity) {
        requirePresent(bond.settleDate(), "settleDate");
        requirePresent(bond.faceValue(), "faceValue");
        requirePresent(bond.cleanPrice(), "cleanPrice");

        BigDecimal faceRate = rateToRub(bond.faceCurrency(), "faceCurrency");
        BigDecimal settlementRate = rateToRub(bond.settlementCurrency(), "settlementCurrency");
        BigDecimal accruedInterest = Objects.requireNonNullElse(bond.accruedInterest(), BigDecimal.ZERO);

        BigDecimal cleanValue = bond.faceValue().multiply(bond.cleanPrice(), MONEY).divide(ONE_HUNDRED, MONEY);
        BigDecimal dirtyPriceInRubles = cleanValue.multiply(faceRate, MONEY)
                .add(accruedInterest.multiply(settlementRate, MONEY), MONEY);
        BigDecimal fairValueInRubles = dirtyPriceInRubles.multiply(BigDecimal.valueOf(quantity), MONEY);

        Double publishedYield = bond.effectiveYield() == null ? null : bond.effectiveYield().doubleValue() / 100;
        List<Flow> flows = projectCashFlows(bond, publishedYield);

        // Cash flows are in face currency, so the yield is solved from the dirty price in face currency
        double yield = publishedYield != null
                ? publishedYield
                : solveYield(flows, dirtyPriceInRubles.divide(faceRate, MONEY).doubleValue());
        if (yield <= -1) {
            throw new IllegalArgumentException("Yield must be greater than -100%; yield=" + yield);
        }

        double durationDays = bond.durationDays() != null && bond.durationDays() > 0
                ? bond.durationDays()
                : macaulayDurationDays(flows, yield);
        double modifiedDuration = durationDays / DAYS_IN_YEAR / (1 + yield);
        double convexity = flows.isEmpty() ? zeroCouponConvexity(durationDays, yield) : convexity(flows, yield);

        double relativePriceChange = -modifiedDuration * ONE_BASIS_POINT
                + 0.5 * convexity * ONE_BASIS_POINT * ONE_BASIS_POINT;
        BigDecimal dv01 = fairValueInRubles.multiply(BigDecimal.valueOf(relativePriceChange), MONEY);

        return new BondRiskFigures(
                money(dirtyPriceInRubles),
                money(fairValueInRubles),
                figure(yield),
                figure(durationDays),
                figure(modifiedDuration),
                figure(convexity),
                money(dv01)
        );
    }

    /**
     * Future payments up to the date yield is calculated to. If it is an offer date, the outstanding face value is
     * redeemed on it at the offer price. Coupons that are not known yet are assumed equal to the last known coupon
     * rate (MOEX methodology), or to the yield if no coupon rate is known (a floater pays about the market rate).
     */
    static List<Flow> projectCashFlows(BondDetails bond, Double yield) {
        LocalDate settleDate = bond.settleDate();
        List<BondDetails.CashFlow> futureCashFlows = Objects.requireNonNullElse(
                        bond.cashFlows(),
                        List.<BondDetails.CashFlow>of()
                ).stream()
                .filter(cashFlow -> cashFlow.paymentDate() != null && cashFlow.paymentDate().isAfter(settleDate))
                .sorted(Comparator.comparing(BondDetails.CashFlow::paymentDate))
                .toList();

        LocalDate lastPaymentDate = futureCashFlows.stream()
                .filter(cashFlow -> !OFFER.equals(cashFlow.type()))
                .map(BondDetails.CashFlow::paymentDate)
                .max(Comparator.naturalOrder())
                .orElse(null);
        LocalDate horizon = bond.yieldDate() != null
                && bond.yieldDate().isAfter(settleDate)
                && lastPaymentDate != null
                && bond.yieldDate().isBefore(lastPaymentDate)
                ? bond.yieldDate()
                : null;

        List<Flow> flows = new ArrayList<>();
        Double lastKnownCouponRate = positiveOrNull(bond.couponPercent());
        LocalDate previousCouponDate = null;

        for (BondDetails.CashFlow cashFlow : futureCashFlows) {
            if (horizon != null && cashFlow.paymentDate().isAfter(horizon)) {
                break;
            }

            switch (Objects.requireNonNullElse(cashFlow.type(), "")) {
                case COUPON -> {
                    double amount;
                    if (cashFlow.amount() != null) {
                        amount = cashFlow.amount().doubleValue();
                        Double rate = positiveOrNull(cashFlow.ratePercent());
                        lastKnownCouponRate = rate != null ? rate : lastKnownCouponRate;
                    } else {
                        double rate = lastKnownCouponRate != null
                                ? lastKnownCouponRate / 100
                                : Objects.requireNonNullElse(yield, 0.0);
                        amount = faceValue(cashFlow, bond) * rate
                                * couponPeriodDays(cashFlow, bond, previousCouponDate) / DAYS_IN_YEAR;
                    }

                    previousCouponDate = cashFlow.paymentDate();
                    addFlow(flows, settleDate, cashFlow.paymentDate(), amount);
                }
                case AMORTIZATION -> addFlow(flows, settleDate, cashFlow.paymentDate(), principal(cashFlow, bond));
                default -> {
                    // An offer is only a possible redemption: it is taken into account at the horizon
                }
            }
        }

        if (horizon != null) {
            double outstandingPrincipal = futureCashFlows.stream()
                    .filter(cashFlow -> AMORTIZATION.equals(cashFlow.type()))
                    .filter(cashFlow -> cashFlow.paymentDate().isAfter(horizon))
                    .mapToDouble(cashFlow -> principal(cashFlow, bond))
                    .sum();
            double offerPrice = futureCashFlows.stream()
                    .filter(cashFlow -> OFFER.equals(cashFlow.type()) && horizon.equals(cashFlow.paymentDate()))
                    .map(cashFlow -> positiveOrNull(cashFlow.ratePercent()))
                    .filter(Objects::nonNull)
                    .findFirst()
                    .orElse(100.0);

            addFlow(flows, settleDate, horizon, outstandingPrincipal * offerPrice / 100);
        }

        return flows;
    }

    /**
     * Yield at which the present value of the flows is equal to the dirty price. The present value decreases
     * monotonically with yield, so bisection always converges.
     */
    static double solveYield(List<Flow> flows, double dirtyPrice) {
        if (flows.isEmpty()) {
            throw new IllegalArgumentException("Yield cannot be solved: the bond has no future cash flows");
        }

        double low = -0.99;
        double high = 100;
        if (presentValue(flows, low) < dirtyPrice || presentValue(flows, high) > dirtyPrice) {
            throw new IllegalArgumentException("Yield cannot be solved for the dirty price; price=" + dirtyPrice);
        }

        for (int i = 0; i < 200 && high - low > 1e-12; i++) {
            double middle = (low + high) / 2;
            if (presentValue(flows, middle) > dirtyPrice) {
                low = middle;
            } else {
                high = middle;
            }
        }

        return (low + high) / 2;
    }

    static double presentValue(List<Flow> flows, double yield) {
        return flows.stream()
                .mapToDouble(flow -> flow.amount() * discountFactor(flow.days(), yield))
                .sum();
    }

    static double macaulayDurationDays(List<Flow> flows, double yield) {
        if (flows.isEmpty()) {
            throw new IllegalArgumentException("Duration cannot be calculated: the bond has no future cash flows");
        }

        double weightedDays = flows.stream()
                .mapToDouble(flow -> flow.days() * flow.amount() * discountFactor(flow.days(), yield))
                .sum();

        return weightedDays / positivePresentValue(flows, yield);
    }

    static double convexity(List<Flow> flows, double yield) {
        double weighted = flows.stream()
                .mapToDouble(flow -> {
                    double years = flow.days() / DAYS_IN_YEAR;
                    return years * (years + 1) * flow.amount() * discountFactor(flow.days(), yield);
                })
                .sum();

        return weighted / (positivePresentValue(flows, yield) * (1 + yield) * (1 + yield));
    }

    private static double positivePresentValue(List<Flow> flows, double yield) {
        double presentValue = presentValue(flows, yield);
        if (!(presentValue > 0)) {
            throw new IllegalArgumentException("Future cash flows of the bond have no value");
        }

        return presentValue;
    }

    /**
     * Convexity of a single payment at the duration. Used only if the snapshot has no cash flows;
     * its share in DV01 is about 0.05%, so the approximation is harmless.
     */
    private static double zeroCouponConvexity(double durationDays, double yield) {
        double years = durationDays / DAYS_IN_YEAR;
        return years * (years + 1) / ((1 + yield) * (1 + yield));
    }

    private static double discountFactor(long days, double yield) {
        return Math.pow(1 + yield, -days / DAYS_IN_YEAR);
    }

    private static void addFlow(List<Flow> flows, LocalDate settleDate, LocalDate paymentDate, double amount) {
        flows.add(new Flow(ChronoUnit.DAYS.between(settleDate, paymentDate), amount));
    }

    private static double principal(BondDetails.CashFlow cashFlow, BondDetails bond) {
        if (cashFlow.amount() != null) {
            return cashFlow.amount().doubleValue();
        }

        return cashFlow.ratePercent() == null ? 0 : faceValue(cashFlow, bond) * cashFlow.ratePercent().doubleValue() / 100;
    }

    private static double faceValue(BondDetails.CashFlow cashFlow, BondDetails bond) {
        return Objects.requireNonNullElse(cashFlow.faceValue(), bond.faceValue()).doubleValue();
    }

    private static long couponPeriodDays(
            BondDetails.CashFlow coupon,
            BondDetails bond,
            LocalDate previousCouponDate
    ) {
        if (coupon.startDate() != null) {
            return ChronoUnit.DAYS.between(coupon.startDate(), coupon.paymentDate());
        }

        if (bond.couponPeriodDays() != null) {
            return bond.couponPeriodDays();
        }

        return previousCouponDate == null ? 0 : ChronoUnit.DAYS.between(previousCouponDate, coupon.paymentDate());
    }

    private static BigDecimal rateToRub(BondDetails.CurrencyRate currencyRate, String name) {
        requirePresent(currencyRate, name);
        requirePresent(currencyRate.rateToRub(), name + ".rateToRub");
        if (currencyRate.rateToRub().signum() <= 0) {
            throw new IllegalArgumentException(name + ".rateToRub must be positive; rate=" + currencyRate.rateToRub());
        }

        return currencyRate.rateToRub();
    }

    private static Double positiveOrNull(BigDecimal value) {
        return value == null || value.signum() <= 0 ? null : value.doubleValue();
    }

    private static void requirePresent(Object value, String name) {
        if (value == null) {
            throw new IllegalArgumentException("Bond snapshot has no " + name);
        }
    }

    private static BigDecimal money(BigDecimal value) {
        return value.setScale(MONEY_SCALE, RoundingMode.HALF_EVEN);
    }

    private static BigDecimal figure(double value) {
        return new BigDecimal(value, FIGURE);
    }
}
