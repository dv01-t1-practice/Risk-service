package team.anonyms.stockcalculator.riskmetricservice.service.calculator;

import java.math.BigDecimal;

/**
 * @param dirtyPriceInRubles one bond: clean price plus accrued interest, converted to rubles
 * @param fairValueInRubles quantity × dirty price
 * @param effectiveYield yield the figures are calculated at, fraction (0.16 for 16%)
 * @param macaulayDurationDays Macaulay duration, days
 * @param modifiedDuration years
 * @param convexity years²
 * @param dv01 change of fair value in rubles if yield grows by one basis point; negative for long positions
 */
public record BondRiskFigures(
        BigDecimal dirtyPriceInRubles,
        BigDecimal fairValueInRubles,
        BigDecimal effectiveYield,
        BigDecimal macaulayDurationDays,
        BigDecimal modifiedDuration,
        BigDecimal convexity,
        BigDecimal dv01
) {
}
