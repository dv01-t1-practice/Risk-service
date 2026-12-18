package team.anonyms.stockcalculator.riskmetricservice.validation;

import team.anonyms.stockcalculator.riskmetricservice.dto.PaginationData;
import team.anonyms.stockcalculator.riskmetricservice.dto.controller.hypotheticaltrade.HypotheticalTradeToCreateControllerDto;
import team.anonyms.stockcalculator.riskmetricservice.dto.controller.hypotheticaltrade.HypotheticalTradeToUpdateControllerDto;
import team.anonyms.stockcalculator.riskmetricservice.dto.controller.scenario.ScenarioToCreateControllerDto;
import team.anonyms.stockcalculator.riskmetricservice.dto.controller.scenario.ScenarioToUpdateControllerDto;
import team.anonyms.stockcalculator.riskmetricservice.entity.RiskMetric;
import team.anonyms.stockcalculator.riskmetricservice.exception.InvalidInputException;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Objects;
import java.util.UUID;

/**
 * Checks input of requests before it reaches the services, so a wrong input is answered with 400 and a message for the
 * user instead of 500 from the database. Valid input is returned normalized: e.g. an ISIN in upper case, a name without
 * spaces around, risk metrics without repeats.
 */
public final class InputValidator {
    public static final int MAX_SCENARIO_NAME_LENGTH = 100;
    public static final int MAX_PAGE_SIZE = 100;

    private static final String SEND_BODY = "Please, send the body as JSON of the type from the API docs: /q/swagger-ui";
    private static final String ENTER_ISIN = "Please, enter the ISIN of a bond: 12 characters, e.g. " + Isin.EXAMPLE;
    private static final String ENTER_POSITION_SIZE = "Please, enter the number of bonds as a whole number from 1 to "
            + Integer.MAX_VALUE;
    private static final String ENTER_SCENARIO_NAME = "Please, enter a name of 1 to " + MAX_SCENARIO_NAME_LENGTH
            + " characters";

    private InputValidator() {
    }

    public static PaginationData pagination(int page, int size) {
        if (page < 0) {
            throw new InvalidInputException(
                    "Page must not be negative; page=" + page,
                    "Please, request pages from 0"
            );
        }

        if (size < 1 || size > MAX_PAGE_SIZE) {
            throw new InvalidInputException(
                    "Page size must be from 1 to " + MAX_PAGE_SIZE + "; size=" + size,
                    "Please, request from 1 to " + MAX_PAGE_SIZE + " scenarios per page"
            );
        }

        return new PaginationData(page, size);
    }

    /**
     * @param name name of the query parameter, e.g. scenarioId
     */
    public static UUID requireQueryId(UUID id, String name) {
        if (id == null) {
            throw new InvalidInputException(
                    "Query parameter " + name + " is required, e.g. ?" + name + "=3fa85f64-5717-4562-b3fc-2c963f66afa6",
                    "Please, send the ID as a UUID"
            );
        }

        return id;
    }

    /**
     * @param name what the ID is, e.g. scenarioId: the ID is the whole body, as a JSON string
     */
    public static UUID requireIdInBody(UUID id, String name) {
        if (id == null) {
            throw new InvalidInputException(
                    "Body must be " + name + " as a JSON string, e.g. \"3fa85f64-5717-4562-b3fc-2c963f66afa6\"",
                    SEND_BODY
            );
        }

        return id;
    }

    public static ScenarioToCreateControllerDto scenarioToCreate(ScenarioToCreateControllerDto dto) {
        requireBody(dto);

        List<HypotheticalTradeToCreateControllerDto> hypotheticalTrades = null;
        if (dto.hypotheticalTrades() != null) {
            hypotheticalTrades = new ArrayList<>();
            for (int i = 0; i < dto.hypotheticalTrades().size(); i++) {
                hypotheticalTrades.add(tradeOfScenario(dto.hypotheticalTrades().get(i), i));
            }
        }

        return new ScenarioToCreateControllerDto(scenarioName(dto.name()), hypotheticalTrades);
    }

    public static ScenarioToUpdateControllerDto scenarioToUpdate(ScenarioToUpdateControllerDto dto) {
        requireBody(dto);

        return new ScenarioToUpdateControllerDto(requireField(dto.scenarioId(), "scenarioId"), scenarioName(dto.name()));
    }

    public static HypotheticalTradeToCreateControllerDto tradeToCreate(HypotheticalTradeToCreateControllerDto dto) {
        requireBody(dto);

        return new HypotheticalTradeToCreateControllerDto(
                isin(dto.isin()),
                positionSize(dto.positionSize()),
                riskMetrics(dto.riskMetrics())
        );
    }

    /**
     * Risk metrics of the trade are not changed here: they are changed by {@code PUT /risk-metric}
     */
    public static HypotheticalTradeToUpdateControllerDto tradeToUpdate(HypotheticalTradeToUpdateControllerDto dto) {
        requireBody(dto);

        return new HypotheticalTradeToUpdateControllerDto(
                requireField(dto.hypotheticalTradeId(), "hypotheticalTradeId"),
                isin(dto.isin()),
                positionSize(dto.positionSize()),
                dto.riskMetrics()
        );
    }

    /**
     * @param riskMetrics the whole body: an empty list removes every risk metric of the trade
     */
    public static List<RiskMetric.Type> riskMetricsToUpdate(List<RiskMetric.Type> riskMetrics) {
        if (riskMetrics == null) {
            throw new InvalidInputException(
                    "Body must be a list of risk metrics, e.g. [\"DV01\"]",
                    SEND_BODY
            );
        }

        return riskMetrics(riskMetrics);
    }

    /**
     * @return the ISIN in upper case and without spaces around
     */
    static String isin(String isin) {
        String normalized = Isin.normalize(isin);

        Isin.findProblem(normalized).ifPresent(problem -> {
            throw new InvalidInputException(problem, ENTER_ISIN);
        });

        return normalized;
    }

    static Integer positionSize(Integer positionSize) {
        if (positionSize == null) {
            throw new InvalidInputException("Position size is required", ENTER_POSITION_SIZE);
        }

        if (positionSize < 1) {
            throw new InvalidInputException(
                    "Position size must be positive; positionSize=" + positionSize,
                    ENTER_POSITION_SIZE
            );
        }

        return positionSize;
    }

    /**
     * @return the name without spaces around
     */
    static String scenarioName(String name) {
        String stripped = name == null ? "" : name.strip();

        if (stripped.isEmpty()) {
            throw new InvalidInputException("Name of the scenario is required", ENTER_SCENARIO_NAME);
        }

        if (stripped.length() > MAX_SCENARIO_NAME_LENGTH) {
            throw new InvalidInputException(
                    "Name of the scenario must have at most " + MAX_SCENARIO_NAME_LENGTH + " characters, but has "
                            + stripped.length(),
                    ENTER_SCENARIO_NAME
            );
        }

        return stripped;
    }

    /**
     * @return the risk metrics without repeats; an empty list for {@code null}
     */
    static List<RiskMetric.Type> riskMetrics(List<RiskMetric.Type> riskMetrics) {
        if (riskMetrics == null) {
            return List.of();
        }

        if (riskMetrics.stream().anyMatch(Objects::isNull)) {
            throw new InvalidInputException(
                    "Risk metric must not be null; riskMetrics=" + riskMetrics,
                    "Please, send risk metrics from the list: " + Arrays.toString(RiskMetric.Type.values())
            );
        }

        return List.copyOf(new LinkedHashSet<>(riskMetrics));
    }

    private static HypotheticalTradeToCreateControllerDto tradeOfScenario(
            HypotheticalTradeToCreateControllerDto dto,
            int index
    ) {
        if (dto == null) {
            throw new InvalidInputException("Hypothetical trade #" + (index + 1) + " is empty", SEND_BODY);
        }

        try {
            return tradeToCreate(dto);
        } catch (InvalidInputException e) {
            throw new InvalidInputException(
                    "Hypothetical trade #" + (index + 1) + " is not valid: " + e.getMessage(),
                    e.getProbableSolution()
            );
        }
    }

    private static void requireBody(Object body) {
        if (body == null) {
            throw new InvalidInputException("Body of the request is empty", SEND_BODY);
        }
    }

    private static UUID requireField(UUID id, String name) {
        if (id == null) {
            throw new InvalidInputException(
                    "Field " + name + " of the body is required",
                    "Please, send the ID as a UUID, e.g. \"3fa85f64-5717-4562-b3fc-2c963f66afa6\""
            );
        }

        return id;
    }
}
