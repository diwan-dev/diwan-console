// --- about start ---
// desc: Tests DiwanConsoleWrongInputException: readers, one message per reason, copies, null
//   refusal and serial form.
// outline: DiwanConsoleWrongInputExceptionTest, missing, assertRefused, contextInputs
// --- about end ---
package org.aristonis.diwan.console.exception;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.aristonis.diwan.console.DiwanConsoleErrorCode;
import org.aristonis.diwan.console.internal.ListChecks;
import org.junit.jupiter.api.Test;

class DiwanConsoleWrongInputExceptionTest {

    private static final String PREFIX = "diwan.console.WRONG_INPUT: ";

    @Test
    void carriesCodeReadersAndContext() {
        DiwanConsoleWrongInputException error =
                new DiwanConsoleWrongInputException(
                        "prune",
                        List.of("days"),
                        WrongInputReason.BAD_VALUE,
                        2,
                        "java.lang.NumberFormatException",
                        "");

        assertEquals(WrongInputReason.BAD_VALUE, error.reason());
        assertEquals(List.of("days"), error.inputs());
        assertEquals(2, error.position());
        assertEquals(DiwanConsoleErrorCode.WRONG_INPUT, error.errorCode());
        assertEquals("prune", error.command());
        assertEquals("java.lang.NumberFormatException", error.causeType());
        Map<String, Object> expected = new LinkedHashMap<>();
        expected.put("command", "prune");
        expected.put("inputs", List.of("days"));
        expected.put("reason", WrongInputReason.BAD_VALUE);
        expected.put("position", 2);
        expected.put("causeType", "java.lang.NumberFormatException");
        assertEquals(expected, error.context());
    }

    @Test
    void everyReasonHasItsOwnSentenceAndNoCause() {
        Map<WrongInputReason, String> sentences = new EnumMap<>(WrongInputReason.class);
        sentences.put(
                WrongInputReason.UNKNOWN_OPTION,
                "unknown option at position 3; to give it as an argument, "
                        + "write -- after the options, then the word");
        sentences.put(
                WrongInputReason.TOO_MANY_ARGUMENTS,
                "too many arguments, the first extra one is at position 3");
        sentences.put(WrongInputReason.MISSING, "a required value is missing for input limit");
        sentences.put(WrongInputReason.REPEATED, "input limit is given again at position 3");
        sentences.put(
                WrongInputReason.VALUE_NOT_EXPECTED,
                "input limit takes no value, but one is given at position 3");
        sentences.put(
                WrongInputReason.VALUE_MISSING,
                "input limit at position 3 has no value; a value that starts with a dash is written"
                        + " as --limit=VALUE");
        sentences.put(
                WrongInputReason.VALUE_NEEDS_EQUALS,
                "a value of input limit at position 3 starts with a dash,"
                        + " write it as --limit=VALUE");
        sentences.put(
                WrongInputReason.JOINED_SHORT_OPTIONS,
                "the word at position 3 joins short options, give each one as its own word;"
                        + " to give it as an argument, write -- after the options, then the word");
        sentences.put(
                WrongInputReason.BAD_VALUE,
                "input limit does not accept the value at position 3");
        sentences.put(
                WrongInputReason.LOST_CHARACTER,
                "the word at position 3 holds a character that was lost");
        assertEquals(Set.of(WrongInputReason.values()), sentences.keySet());

        for (Map.Entry<WrongInputReason, String> entry : sentences.entrySet()) {
            DiwanConsoleWrongInputException error =
                    new DiwanConsoleWrongInputException(
                            "prune", List.of("limit"), entry.getKey(), 3, "", "");

            assertEquals(entry.getKey(), error.reason());
            assertEquals(List.of("limit"), error.inputs());
            assertEquals(3, error.position());
            assertEquals(PREFIX + entry.getValue(), error.getMessage());
            assertNull(error.getCause(), entry.getKey().name());
            assertEquals(0, error.getSuppressed().length, entry.getKey().name());
        }
    }

    @Test
    void missingInputsKeepTheOrderGiven() {
        DiwanConsoleWrongInputException error =
                new DiwanConsoleWrongInputException(
                        "copy",
                        List.of("c", "a", "b"),
                        WrongInputReason.MISSING,
                        0,
                        "",
                        "");

        assertEquals(WrongInputReason.MISSING, error.reason());
        assertEquals(List.of("c", "a", "b"), error.inputs());
        assertEquals(0, error.position());
        assertEquals(PREFIX + "a required value is missing for input c, a, b", error.getMessage());
    }

    @Test
    void expectedTextIsInTheMessageOnly() {
        DiwanConsoleWrongInputException error =
                new DiwanConsoleWrongInputException(
                        "paint",
                        List.of("colour"),
                        WrongInputReason.BAD_VALUE,
                        1,
                        "",
                        "one of red, blue, green");

        assertEquals(
                PREFIX + "input colour does not accept the value at position 1;"
                        + " expected: one of red, blue, green",
                error.getMessage());
        assertEquals(
                "{command=paint, inputs=[colour], reason=BAD_VALUE, position=1, causeType=}",
                error.context().toString());
    }

    @Test
    void changingTheCallerListChangesNothing() {
        List<String> inputs = new ArrayList<>(Arrays.asList("colour"));
        DiwanConsoleWrongInputException error =
                new DiwanConsoleWrongInputException(
                        "paint", inputs, WrongInputReason.BAD_VALUE, 1, "", "");

        inputs.set(0, "changed");
        inputs.add("more");

        assertEquals(List.of("colour"), error.inputs());
        assertEquals(List.of("colour"), error.context().get("inputs"));
        assertEquals(
                PREFIX + "input colour does not accept the value at position 1",
                error.getMessage());
    }

    @Test
    void theInputsListRefusesEveryChange() {
        DiwanConsoleWrongInputException error = missing(List.of("b", "a"));
        assertEquals(List.of("b", "a"), error.inputs());

        assertEquals(List.of("b", "a"), contextInputs(error));
        ListChecks.assertRefusesEveryChange(error.inputs(), "x");
        ListChecks.assertRefusesEveryChange(contextInputs(error), "x");
        assertThrows(UnsupportedOperationException.class, () -> error.context().clear());
    }

    @Test
    void anEmptyInputsListRefusesEveryChange() {
        DiwanConsoleWrongInputException error = missing(List.of());
        assertEquals(List.of(), error.inputs());
        assertEquals(List.of(), contextInputs(error));

        ListChecks.assertRefusesEveryChange(error.inputs(), "x");
        ListChecks.assertRefusesEveryChange(contextInputs(error), "x");
    }

    @Test
    void nullArgumentsAndElementsAreRefused() {
        List<String> none = List.of();
        List<String> holdsNull = Collections.singletonList(null);
        WrongInputReason reason = WrongInputReason.MISSING;

        assertRefused(null, none, reason, "", "");
        assertRefused("c", null, reason, "", "");
        assertRefused("c", holdsNull, reason, "", "");
        assertRefused("c", none, null, "", "");
        assertRefused("c", none, reason, null, "");
        assertRefused("c", none, reason, "", null);
    }

    @Test
    void serialFormKeepsCodeContextAndReaders() throws Exception {
        DiwanConsoleWrongInputException original =
                new DiwanConsoleWrongInputException(
                        "prune",
                        List.of("days"),
                        WrongInputReason.BAD_VALUE,
                        2,
                        "java.lang.NumberFormatException",
                        "");

        DiwanConsoleWrongInputException copy =
                SerialRoundTrip.copyOf(original, DiwanConsoleWrongInputException.class);

        assertEquals(WrongInputReason.BAD_VALUE, copy.reason());
        assertEquals(List.of("days"), copy.inputs());
        assertEquals(2, copy.position());
        assertEquals(DiwanConsoleErrorCode.WRONG_INPUT, copy.errorCode());
        assertEquals("prune", copy.command());
        assertEquals("java.lang.NumberFormatException", copy.causeType());
        assertEquals(
                "{command=prune, inputs=[days], reason=BAD_VALUE, position=2,"
                        + " causeType=java.lang.NumberFormatException}",
                copy.context().toString());
        assertThrows(UnsupportedOperationException.class, () -> copy.inputs().add("x"));
    }

    private static DiwanConsoleWrongInputException missing(List<String> inputs) {
        return new DiwanConsoleWrongInputException(
                "copy", inputs, WrongInputReason.MISSING, 0, "", "");
    }

    private static void assertRefused(
            String command,
            List<String> inputs,
            WrongInputReason reason,
            String causeType,
            String expected) {
        assertThrows(
                NullPointerException.class,
                () -> new DiwanConsoleWrongInputException(
                        command, inputs, reason, 1, causeType, expected));
    }

    @SuppressWarnings("unchecked")
    private static List<String> contextInputs(DiwanConsoleWrongInputException error) {
        return (List<String>) error.context().get("inputs");
    }
}
