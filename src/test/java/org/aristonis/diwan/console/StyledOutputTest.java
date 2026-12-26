// --- about start ---
// desc: Tests the exact text and writer of each status line and of a table.
// outline: StyledOutputTest, styled, line
// --- about end ---
package org.aristonis.diwan.console;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.io.PrintWriter;
import java.io.StringWriter;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.function.BiConsumer;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

class StyledOutputTest {

    private final StringWriter outputText = new StringWriter();
    private final StringWriter errorText = new StringWriter();

    static Stream<Arguments> lines() {
        return Stream.of(
                line("info", StyledOutput::info, "32", false),
                line("comment", StyledOutput::comment, "33", false),
                line("success", StyledOutput::success, "32;1", false),
                line("warn", StyledOutput::warn, "33", true),
                line("error", StyledOutput::error, "37;41", true));
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("lines")
    void eachLineHasItsCodeOnItsOwnWriter(String name,
            BiConsumer<StyledOutput, String> print, String code, boolean toErrors) {
        print.accept(styled(true, true), "text");

        String expected = "\u001B[" + code + "mtext\u001B[0m" + System.lineSeparator();
        assertEquals(toErrors ? "" : expected, outputText.toString());
        assertEquals(toErrors ? expected : "", errorText.toString());
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("lines")
    void colourFollowsTheWriterOfTheLine(String name,
            BiConsumer<StyledOutput, String> print, String code, boolean toErrors) {
        print.accept(styled(true, false), "a");
        print.accept(styled(false, true), "b");

        String end = System.lineSeparator();
        String coloredA = "\u001B[" + code + "ma\u001B[0m" + end;
        String coloredB = "\u001B[" + code + "mb\u001B[0m" + end;
        assertEquals(toErrors ? "" : coloredA + "b" + end, outputText.toString());
        assertEquals(toErrors ? "a" + end + coloredB : "", errorText.toString());
    }

    @Test
    void aTableIsWrittenLineByLineToTheOutputWithoutColour() {
        styled(true, true).table(
                Arrays.asList("id", "name"), Arrays.asList(Arrays.asList(1, "ann")));

        String expected = String.join(System.lineSeparator(),
                "+----+------+",
                "| id | name |",
                "+----+------+",
                "| 1  | ann  |",
                "+----+------+",
                "");
        assertEquals(expected, outputText.toString());
        assertEquals("", errorText.toString());
    }

    @Test
    void aTableWithoutColumnsPrintsNothing() {
        styled(true, true).table(
                Collections.<String>emptyList(), Collections.<List<Object>>emptyList());

        assertEquals("", outputText.toString());
    }

    @Test
    void aNullArgumentIsRefusedAndNothingIsWritten() {
        StyledOutput styled = styled(true, true);
        Class<NullPointerException> refused = NullPointerException.class;
        List<List<Object>> rows = Collections.emptyList();

        assertThrows(refused, () -> styled.info(null));
        assertThrows(refused, () -> styled.comment(null));
        assertThrows(refused, () -> styled.success(null));
        assertThrows(refused, () -> styled.warn(null));
        assertThrows(refused, () -> styled.error(null));
        assertThrows(refused, () -> styled.table(null, rows));
        assertThrows(refused, () -> styled.table(Arrays.asList("id"), null));
        assertThrows(refused, () -> styled.table(
                Arrays.asList("id"), Collections.singletonList((List<Object>) null)));
        assertEquals("", outputText.toString());
        assertEquals("", errorText.toString());
    }

    private StyledOutput styled(boolean colorOutput, boolean colorErrors) {
        return new StyledOutput(new PrintWriter(outputText), new PrintWriter(errorText),
                colorOutput, colorErrors);
    }

    private static Arguments line(String name, BiConsumer<StyledOutput, String> print,
            String code, boolean toErrors) {
        return Arguments.of(name, print, code, toErrors);
    }
}
