package team.anonyms.stockcalculator.riskmetricservice.validation;

import org.junit.jupiter.api.Test;
import team.anonyms.stockcalculator.riskmetricservice.dto.PaginationData;
import team.anonyms.stockcalculator.riskmetricservice.dto.controller.hypotheticaltrade.HypotheticalTradeToCreateControllerDto;
import team.anonyms.stockcalculator.riskmetricservice.dto.controller.hypotheticaltrade.HypotheticalTradeToUpdateControllerDto;
import team.anonyms.stockcalculator.riskmetricservice.dto.controller.scenario.ScenarioToCreateControllerDto;
import team.anonyms.stockcalculator.riskmetricservice.dto.controller.scenario.ScenarioToUpdateControllerDto;
import team.anonyms.stockcalculator.riskmetricservice.entity.RiskMetric;
import team.anonyms.stockcalculator.riskmetricservice.exception.InvalidInputException;

import java.util.Arrays;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class InputValidatorTest {
    private static final List<RiskMetric.Type> DV01 = List.of(RiskMetric.Type.DV01);

    @Test
    void tradeIsNormalized() {
        HypotheticalTradeToCreateControllerDto trade = InputValidator.tradeToCreate(
                new HypotheticalTradeToCreateControllerDto(
                        " ru000a1038v6 ",
                        10,
                        List.of(RiskMetric.Type.DV01, RiskMetric.Type.DV01)
                )
        );

        assertEquals("RU000A1038V6", trade.isin());
        assertEquals(10, trade.positionSize());
        assertEquals(DV01, trade.riskMetrics());
    }

    @Test
    void tradeWithoutRiskMetricsHasEmptyList() {
        assertEquals(
                List.of(),
                InputValidator.tradeToCreate(new HypotheticalTradeToCreateControllerDto("RU000A1038V6", 1, null))
                        .riskMetrics()
        );
    }

    @Test
    void tradeWithWrongIsinIsRejectedWithReason() {
        InvalidInputException e = assertThrows(
                InvalidInputException.class,
                () -> InputValidator.tradeToCreate(new HypotheticalTradeToCreateControllerDto("RU000A1038V7", 1, DV01))
        );

        assertTrue(e.getMessage().startsWith("Check digit of the ISIN does not match"), e.getMessage());
        assertTrue(e.getProbableSolution().contains("12 characters"), e.getProbableSolution());
        assertThrows(
                InvalidInputException.class,
                () -> InputValidator.tradeToCreate(new HypotheticalTradeToCreateControllerDto(null, 1, DV01))
        );
    }

    @Test
    void positionSizeMustBePositive() {
        for (Integer positionSize : new Integer[]{null, 0, -5}) {
            assertThrows(
                    InvalidInputException.class,
                    () -> InputValidator.tradeToCreate(
                            new HypotheticalTradeToCreateControllerDto("RU000A1038V6", positionSize, DV01)
                    ),
                    String.valueOf(positionSize)
            );
        }
    }

    @Test
    void riskMetricMustNotBeNull() {
        assertThrows(
                InvalidInputException.class,
                () -> InputValidator.tradeToCreate(new HypotheticalTradeToCreateControllerDto(
                        "RU000A1038V6",
                        1,
                        Arrays.asList(RiskMetric.Type.DV01, null)
                ))
        );
        assertThrows(InvalidInputException.class, () -> InputValidator.riskMetricsToUpdate(null));
        assertEquals(List.of(), InputValidator.riskMetricsToUpdate(List.of()));
    }

    @Test
    void emptyBodyIsRejected() {
        assertThrows(InvalidInputException.class, () -> InputValidator.tradeToCreate(null));
        assertThrows(InvalidInputException.class, () -> InputValidator.tradeToUpdate(null));
        assertThrows(InvalidInputException.class, () -> InputValidator.scenarioToCreate(null));
        assertThrows(InvalidInputException.class, () -> InputValidator.scenarioToUpdate(null));
    }

    @Test
    void updatedTradeNeedsItsId() {
        assertThrows(
                InvalidInputException.class,
                () -> InputValidator.tradeToUpdate(
                        new HypotheticalTradeToUpdateControllerDto(null, "RU000A1038V6", 1, DV01)
                )
        );
    }

    @Test
    void scenarioNameIsStrippedAndLimited() {
        assertEquals(
                "Bonds",
                InputValidator.scenarioToCreate(new ScenarioToCreateControllerDto("  Bonds ", null)).name()
        );
        assertNull(InputValidator.scenarioToCreate(new ScenarioToCreateControllerDto("Bonds", null)).hypotheticalTrades());

        for (String name : new String[]{null, "", "   ", "x".repeat(InputValidator.MAX_SCENARIO_NAME_LENGTH + 1)}) {
            assertThrows(
                    InvalidInputException.class,
                    () -> InputValidator.scenarioToUpdate(new ScenarioToUpdateControllerDto(UUID.randomUUID(), name)),
                    name
            );
        }
    }

    @Test
    void wrongTradeOfNewScenarioIsNamed() {
        InvalidInputException e = assertThrows(
                InvalidInputException.class,
                () -> InputValidator.scenarioToCreate(new ScenarioToCreateControllerDto("Bonds", List.of(
                        new HypotheticalTradeToCreateControllerDto("RU000A1038V6", 1, DV01),
                        new HypotheticalTradeToCreateControllerDto("RU000A1038V6", 0, DV01)
                )))
        );

        assertTrue(e.getMessage().startsWith("Hypothetical trade #2 is not valid: Position size"), e.getMessage());
    }

    @Test
    void acceptsMaximumLengthAfterTrimmingAndPreservesUpdateIds() {
        UUID id = UUID.randomUUID();
        String name = "x".repeat(InputValidator.MAX_SCENARIO_NAME_LENGTH);
        var scenario = new ScenarioToUpdateControllerDto(id, " " + name + " ");
        var trade = new HypotheticalTradeToUpdateControllerDto(id, " ru000a1038v6 ", Integer.MAX_VALUE, DV01);

        assertEquals(new ScenarioToUpdateControllerDto(id, name), InputValidator.scenarioToUpdate(scenario));
        assertEquals(new HypotheticalTradeToUpdateControllerDto(id, "RU000A1038V6", Integer.MAX_VALUE, DV01),
                InputValidator.tradeToUpdate(trade));
        assertEquals(id, InputValidator.requireIdInBody(id, "scenarioId"));
        assertEquals(DV01, InputValidator.riskMetricsToUpdate(List.of(RiskMetric.Type.DV01, RiskMetric.Type.DV01)));
    }

    @Test
    void validatesEveryNestedTradeAndPreservesOrder() {
        var first = new HypotheticalTradeToCreateControllerDto(" ru000a1038v6 ", 1, null);
        var second = new HypotheticalTradeToCreateControllerDto("RU000A1038V6", 2, DV01);
        var input = new ScenarioToCreateControllerDto("Bonds", List.of(first, second));

        assertEquals(List.of(new HypotheticalTradeToCreateControllerDto("RU000A1038V6", 1, List.of()), second),
                InputValidator.scenarioToCreate(input).hypotheticalTrades());
        var invalid = new ScenarioToCreateControllerDto("Bonds", Arrays.asList(first, null));
        var error = assertThrows(InvalidInputException.class, () -> InputValidator.scenarioToCreate(invalid));
        assertEquals("Hypothetical trade #2 is empty", error.getMessage());
    }

    @Test
    void pageIsChecked() {
        assertEquals(new PaginationData(0, 1), InputValidator.pagination(0, 1));
        int maxSize = InputValidator.MAX_PAGE_SIZE;
        assertEquals(new PaginationData(1, maxSize), InputValidator.pagination(1, maxSize));
        assertEquals(new PaginationData(0, 20), InputValidator.pagination(0, 20));
        assertThrows(InvalidInputException.class, () -> InputValidator.pagination(-1, 20));
        assertThrows(InvalidInputException.class, () -> InputValidator.pagination(0, 0));
        assertThrows(
                InvalidInputException.class,
                () -> InputValidator.pagination(0, InputValidator.MAX_PAGE_SIZE + 1)
        );
    }

    @Test
    void requiredIdsAreChecked() {
        UUID id = UUID.randomUUID();

        assertEquals(id, InputValidator.requireQueryId(id, "scenarioId"));
        assertTrue(
                assertThrows(InvalidInputException.class, () -> InputValidator.requireQueryId(null, "scenarioId"))
                        .getMessage().startsWith("Query parameter scenarioId is required")
        );
        assertThrows(InvalidInputException.class, () -> InputValidator.requireIdInBody(null, "scenarioId"));
    }
}
