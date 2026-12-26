package team.anonyms.stockcalculator.riskmetricservice.validation;

import org.junit.jupiter.api.Test;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class IsinTest {
    @Test
    void isinsOfMoexAreValid() {
        // OFZ, a bond in yuan, a MOEX code of OFZ and a share of a foreign company
        for (String isin : new String[]{"RU000A1038V6", "RU000A10DQA8", "SU26238RMFS4", "US0378331005"}) {
            assertEquals(Optional.empty(), Isin.findProblem(isin), isin);
        }
    }

    @Test
    void isinIsNormalizedAsMoexHasIt() {
        assertEquals("RU000A1038V6", Isin.normalize("  ru000a1038v6 "));
        assertEquals("", Isin.normalize(null));
    }

    @Test
    void emptyIsinIsNotValid() {
        assertEquals(Optional.of("ISIN is empty"), Isin.findProblem(""));
    }

    @Test
    void isinOfWrongLengthIsNotValid() {
        assertEquals(
                Optional.of("ISIN must have 12 characters, but has 11; isin=RU000A1038V"),
                Isin.findProblem("RU000A1038V")
        );
        assertTrue(Isin.findProblem("RU000A1038V66").isPresent());
    }

    @Test
    void exactQuoteLimitIsNotTruncated() {
        String input = "X".repeat(40);
        assertEquals("ISIN must have 12 characters, but has 40; isin=" + input, Isin.findProblem(input).orElseThrow());
        assertTrue(Isin.findProblem(input + "Y").orElseThrow().endsWith(input + "..."));
    }

    @Test
    void longInputIsCutInMessage() {
        String problem = Isin.findProblem("A".repeat(1000)).orElseThrow();

        assertTrue(problem.endsWith("isin=" + "A".repeat(40) + "..."), problem);
    }

    @Test
    void isinOfWrongFormatIsNotValid() {
        // A digit in the country code, a sign, a letter as the check digit
        for (String isin : new String[]{"1U000A1038V6", "RU000A1038-6", "RU000A1038VX"}) {
            assertTrue(
                    Isin.findProblem(isin).orElseThrow().startsWith("ISIN must consist of 2 letters of a country code"),
                    isin
            );
        }
    }

    @Test
    void isinWithTypoIsNotValid() {
        // The check digit is changed, the letter O is typed instead of zero, two digits are swapped
        for (String isin : new String[]{"RU000A1038V7", "RU000A1O38V6", "RU000A1083V6"}) {
            assertTrue(Isin.findProblem(isin).orElseThrow().startsWith("Check digit of the ISIN does not match"), isin);
        }
    }
}
