// --- about start ---
// desc: Reads whole numbers and decimals written in ASCII digits, and refuses them without
//   repeating the typed text.
// outline: NumberText, toInt, toLong, toDecimal, isWholeForm, isDecimalForm, isDigits
// --- about end ---
package org.aristonis.diwan.console.input;

import java.math.BigDecimal;

/**
 * Reads numbers in the one form every platform shares: an optional leading minus and ASCII
 * digits, for a decimal also one point with digits on both sides.
 *
 * <p>The JDK parsers also take a leading plus, digits of other scripts and exponents, and put the
 * text into their message. So each text is checked first, and every refusal is a
 * {@link NumberFormatException} with a fixed message and no cause.
 */
final class NumberText {

    private static final String NOT_WHOLE = "not a whole number";
    private static final String OUT_OF_RANGE = "whole number out of range";
    private static final String NOT_DECIMAL = "not a decimal";
    private static final String DECIMAL_TOO_LONG = "decimal too long";
    private static final char MINUS = '-';
    private static final char POINT = '.';

    private NumberText() {
    }

    /**
     * Reads a whole number that fits an {@code int}.
     *
     * @param text the text to read
     * @return the number
     * @throws NumberFormatException if the text is not a whole number or is out of range
     * @throws NullPointerException if {@code text} is {@code null}
     */
    static int toInt(String text) {
        long number = toLong(text);
        if (number < Integer.MIN_VALUE || number > Integer.MAX_VALUE) {
            throw new NumberFormatException(OUT_OF_RANGE);
        }
        return (int) number;
    }

    /**
     * Reads a whole number that fits a {@code long}.
     *
     * @param text the text to read
     * @return the number
     * @throws NumberFormatException if the text is not a whole number or is out of range
     * @throws NullPointerException if {@code text} is {@code null}
     */
    static long toLong(String text) {
        if (!isWholeForm(text)) {
            throw new NumberFormatException(NOT_WHOLE);
        }
        try {
            return Long.parseLong(text);
        } catch (NumberFormatException outOfRange) {
            // The caught message holds the typed text, so it is not kept as a cause.
            throw new NumberFormatException(OUT_OF_RANGE);
        }
    }

    /**
     * Reads a decimal, keeping the scale as typed.
     *
     * @param text the text to read
     * @param maxLength the most characters the text may have
     * @return the number
     * @throws NumberFormatException if the text is too long or is not a decimal
     * @throws NullPointerException if {@code text} is {@code null}
     */
    static BigDecimal toDecimal(String text, int maxLength) {
        // The length comes first: the cost of building a BigDecimal grows fast with it.
        if (text.length() > maxLength) {
            throw new NumberFormatException(DECIMAL_TOO_LONG);
        }
        if (!isDecimalForm(text)) {
            throw new NumberFormatException(NOT_DECIMAL);
        }
        return new BigDecimal(text);
    }

    private static boolean isWholeForm(String text) {
        return isDigits(text, digitsStart(text), text.length());
    }

    private static boolean isDecimalForm(String text) {
        int start = digitsStart(text);
        int point = text.indexOf(POINT);
        if (point < 0) {
            return isDigits(text, start, text.length());
        }
        return isDigits(text, start, point) && isDigits(text, point + 1, text.length());
    }

    private static int digitsStart(String text) {
        return !text.isEmpty() && text.charAt(0) == MINUS ? 1 : 0;
    }

    private static boolean isDigits(String text, int from, int to) {
        for (int i = from; i < to; i++) {
            char c = text.charAt(i);
            if (c < '0' || c > '9') {
                return false;
            }
        }
        return from < to;
    }
}
