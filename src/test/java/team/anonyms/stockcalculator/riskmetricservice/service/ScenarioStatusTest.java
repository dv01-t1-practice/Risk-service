package team.anonyms.stockcalculator.riskmetricservice.service;

import org.junit.jupiter.api.Test;
import team.anonyms.stockcalculator.riskmetricservice.entity.HypotheticalTrade.CalculationStatus;
import team.anonyms.stockcalculator.riskmetricservice.entity.Scenario.ScenarioStatus;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;

class ScenarioStatusTest {
    @Test
    void scenarioIsParsingWhileAnyTradeIsParsing() {
        assertEquals(
                ScenarioStatus.PARSING,
                ScenarioService.deriveStatus(Map.of(
                        CalculationStatus.PARSING, 1L,
                        CalculationStatus.CREATED, 2L,
                        CalculationStatus.CALCULATED, 3L
                ))
        );
    }

    @Test
    void scenarioIsCalculatedWhenEveryTradeIsCalculatedOrFailed() {
        assertEquals(
                ScenarioStatus.CALCULATED,
                ScenarioService.deriveStatus(Map.of(CalculationStatus.CALCULATED, 2L, CalculationStatus.FAILED, 1L))
        );
        assertEquals(ScenarioStatus.CALCULATED, ScenarioService.deriveStatus(Map.of(CalculationStatus.FAILED, 1L)));
    }

    @Test
    void parsingTimeoutIsDescribedForUsers() {
        assertEquals("10 minutes", RiskMetricCalculationService.describe(java.time.Duration.ofMinutes(10)));
        assertEquals("1 minute", RiskMetricCalculationService.describe(java.time.Duration.ofMinutes(1)));
        assertEquals("45 seconds", RiskMetricCalculationService.describe(java.time.Duration.ofSeconds(45)));
        assertEquals("90 seconds", RiskMetricCalculationService.describe(java.time.Duration.ofSeconds(90)));
    }

    @Test
    void scenarioIsCreatedIfAnyTradeIsNotCalculatedOrThereAreNoTrades() {
        assertEquals(
                ScenarioStatus.CREATED,
                ScenarioService.deriveStatus(Map.of(CalculationStatus.CALCULATED, 2L, CalculationStatus.CREATED, 1L))
        );
        assertEquals(ScenarioStatus.CREATED, ScenarioService.deriveStatus(Map.of()));
    }
}
