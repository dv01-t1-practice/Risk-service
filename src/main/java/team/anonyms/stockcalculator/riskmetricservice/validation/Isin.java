package team.anonyms.stockcalculator.riskmetricservice.validation;

import java.util.Locale;
import java.util.Optional;
import java.util.regex.Pattern;

/**
 * ISIN (ISO 6166): 2 letters of a country, 9 letters or digits of the security and a check digit, e.g. RU000A1038V6.
 * Codes of OFZ on MOEX, e.g. SU26238RMFS4, have the same form. The parsing service checks ISINs by the same rules.
 */
public final class Isin {
    public static final int LENGTH = 12;
    public static final String EXAMPLE = "RU000A1038V6";

    private static final Pattern FORMAT = Pattern.compile("[A-Z]{2}[A-Z0-9]{9}[0-9]");
    private static final int MAX_QUOTED_LENGTH = 40;

    private Isin() {
    }

    /**
     * @return the ISIN without spaces around and in upper case, as MOEX has it; empty for {@code null}
     */
    public static String normalize(String isin) {
        return isin == null ? "" : isin.strip().toUpperCase(Locale.ROOT);
    }

    /**
     * @param isin a {@link #normalize(String) normalized} ISIN
     * @return why the ISIN is not valid; empty if it is valid
     */
    public static Optional<String> findProblem(String isin) {
        if (isin.isEmpty()) {
            return Optional.of("ISIN is empty");
        }

        if (isin.length() != LENGTH) {
            return Optional.of("ISIN must have " + LENGTH + " characters, but has " + isin.length() + "; isin="
                    + quote(isin));
        }

        if (!FORMAT.matcher(isin).matches()) {
            return Optional.of("ISIN must consist of 2 letters of a country code, 9 letters or digits and a check "
                    + "digit; isin=" + quote(isin));
        }

        if (!checkDigitMatches(isin)) {
            return Optional.of("Check digit of the ISIN does not match its other characters, so the ISIN has a typo; "
                    + "isin=" + isin);
        }

        return Optional.empty();
    }

    /**
     * Letters are replaced with numbers, A=10 ... Z=35, and the Luhn algorithm is applied to the digits
     *
     * @param isin an ISIN of the valid format
     */
    static boolean checkDigitMatches(String isin) {
        StringBuilder digits = new StringBuilder();
        for (char character : isin.toCharArray()) {
            digits.append(Character.digit(character, Character.MAX_RADIX));
        }

        int sum = 0;
        boolean doubled = false;
        for (int i = digits.length() - 1; i >= 0; i--) {
            int digit = digits.charAt(i) - '0';
            if (doubled) {
                digit *= 2;
                if (digit > 9) {
                    digit -= 9;
                }
            }

            sum += digit;
            doubled = !doubled;
        }

        return sum % 10 == 0;
    }

    /**
     * @return the input as it is cited in messages: a very long one is cut
     */
    private static String quote(String input) {
        return input.length() <= MAX_QUOTED_LENGTH ? input : input.substring(0, MAX_QUOTED_LENGTH) + "...";
    }
}
