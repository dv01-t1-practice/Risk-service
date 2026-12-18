package team.anonyms.stockcalculator.riskmetricservice.exception;

import lombok.Getter;

/**
 * Input of a request is not valid, e.g. an ISIN with a typo: answered with 400, the message and the probable solution
 */
@Getter
public class InvalidInputException extends RuntimeException {
    private final String probableSolution;

    public InvalidInputException(String message, String probableSolution) {
        super(message);
        this.probableSolution = probableSolution;
    }
}
