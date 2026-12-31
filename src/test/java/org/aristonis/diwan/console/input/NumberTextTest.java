// --- about start ---
// desc: Tests NumberText: the forms and limits of whole numbers and decimals, and refusals that
//   never hold the typed text.
// outline: NumberTextTest
// --- about end ---
package org.aristonis.diwan.console.input;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.io.PrintWriter;
import java.io.StringWriter;
import java.math.BigDecimal;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.function.Executable;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class NumberTextTest {

    private static final int MAX_LENGTH = 1000;
    private static final String SENTINEL = "zqxsecret";

    @ParameterizedTest
    @ValueSource(strings = {"", "-", "+5", "1e3", "\u0665", "-\u0665", "\uFF15", " 5", "5 ",
            "5\n", "5\r", "--5", "5-", "1.5", "0x1F", "1_000", "five"})
    void wholeNumbersRefuseOtherForms(String text) {
        assertThrows(NumberFormatException.class, () -> NumberText.toInt(text));
        assertThrows(NumberFormatException.class, () -> NumberText.toLong(text));
    }

    @Test
    void wholeNumbersReadLeadingZeroAndMinusZero() {
        assertEquals(5, NumberText.toInt("05"));
        assertEquals(0, NumberText.toInt("-0"));
        assertEquals(-12, NumberText.toInt("-12"));
        assertEquals(5L, NumberText.toLong("05"));
        assertEquals(0L, NumberText.toLong("-0"));
        assertEquals(-12L, NumberText.toLong("-12"));
    }

    @Test
    void intAcceptsItsLimitsAndRefusesOnePast() {
        assertEquals(-2147483648, NumberText.toInt("-2147483648"));
        assertEquals(2147483647, NumberText.toInt("2147483647"));
        assertThrows(NumberFormatException.class, () -> NumberText.toInt("-2147483649"));
        assertThrows(NumberFormatException.class, () -> NumberText.toInt("2147483648"));
    }

    @Test
    void longAcceptsItsLimitsAndRefusesOnePast() {
        assertEquals(-9223372036854775807L - 1, NumberText.toLong("-9223372036854775808"));
        assertEquals(9223372036854775807L, NumberText.toLong("9223372036854775807"));
        assertThrows(
                NumberFormatException.class, () -> NumberText.toLong("-9223372036854775809"));
        assertThrows(
                NumberFormatException.class, () -> NumberText.toLong("9223372036854775808"));
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "-", "+5", "1e3", "1.5e3", ".5", "5.", "-.5", "-5.", "1.2.3",
            "1,5", "\u0665", "1.\u0665", " 5", "5 ", "5\n", "5\r", "NaN"})
    void decimalRefusesOtherForms(String text) {
        assertThrows(NumberFormatException.class, () -> NumberText.toDecimal(text, MAX_LENGTH));
    }

    @Test
    void decimalKeepsTheTypedScale() {
        assertEquals(new BigDecimal("1.50"), NumberText.toDecimal("1.50", MAX_LENGTH));
        assertEquals(new BigDecimal("-12.25"), NumberText.toDecimal("-12.25", MAX_LENGTH));
        assertEquals(new BigDecimal("5"), NumberText.toDecimal("05", MAX_LENGTH));
        assertEquals(new BigDecimal("0"), NumberText.toDecimal("-0", MAX_LENGTH));
    }

    @Test
    void decimalAcceptsTheMaximumLengthAndRefusesOneMore() {
        String atLimit = "1".repeat(1000);
        String pastLimit = "1".repeat(1001);

        BigDecimal value = NumberText.toDecimal(atLimit, MAX_LENGTH);

        assertEquals(1000, value.precision());
        assertThrows(
                NumberFormatException.class, () -> NumberText.toDecimal(pastLimit, MAX_LENGTH));
    }

    @Test
    void refusalsNeverHoldTheTypedText() {
        assertFixedRefusal("not a whole number", () -> NumberText.toInt(SENTINEL));
        assertFixedRefusal("not a whole number", () -> NumberText.toLong(SENTINEL));
        assertFixedRefusal("not a decimal", () -> NumberText.toDecimal(SENTINEL, MAX_LENGTH));
        assertFixedRefusal("decimal too long", () -> NumberText.toDecimal(SENTINEL, 3));
        assertFixedRefusal(
                "whole number out of range", () -> NumberText.toInt("77777777777"));
        assertFixedRefusal(
                "whole number out of range", () -> NumberText.toLong("77777777777777777777"));
    }

    private static void assertFixedRefusal(String message, Executable call) {
        NumberFormatException refused = assertThrows(NumberFormatException.class, call);

        assertEquals(message, refused.getMessage());
        assertNull(refused.getCause());
        assertEquals(0, refused.getSuppressed().length);
        StringWriter trace = new StringWriter();
        refused.printStackTrace(new PrintWriter(trace));
        assertFalse(trace.toString().contains(SENTINEL), trace.toString());
        assertFalse(trace.toString().contains("7777777"), trace.toString());
    }
}
