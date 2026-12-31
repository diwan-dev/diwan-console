// --- about start ---
// desc: Tests the exact text of a status line, with and without colour.
// outline: StyledLinesTest, printed, RecordingWriter
// --- about end ---
package org.aristonis.diwan.console.internal.style;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.io.PrintWriter;
import java.io.StringWriter;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class StyledLinesTest {

    private static final String END = System.lineSeparator();

    private static String printed(String text, LineStyle style, boolean color) {
        StringWriter written = new StringWriter();
        PrintWriter writer = new PrintWriter(written);
        StyledLines.print(text, style, color, writer);
        writer.flush();
        return written.toString();
    }

    @ParameterizedTest
    @CsvSource({"INFO,32", "COMMENT,33", "SUCCESS,32;1", "WARN,33", "ERROR,37;41"})
    void eachStyleWrapsTheTextInItsCode(LineStyle style, String code) {
        assertEquals("\u001B[" + code + "mtext\u001B[0m" + END, printed("text", style, true));
    }

    @ParameterizedTest
    @CsvSource({"INFO", "COMMENT", "SUCCESS", "WARN", "ERROR"})
    void withoutColourTheLineIsTheTextAlone(LineStyle style) {
        assertEquals("text" + END, printed("text", style, false));
    }

    @Test
    void eachLineHasItsOwnColour() {
        assertEquals("\u001B[32ma\u001B[0m" + END + "\u001B[32mb\u001B[0m" + END,
                printed("a\nb", LineStyle.INFO, true));
    }

    @Test
    void anEmptyLineHasNoCodes() {
        assertEquals(END, printed("", LineStyle.WARN, true));
        assertEquals("\u001B[33ma\u001B[0m" + END + END, printed("a\n", LineStyle.WARN, true));
    }

    @Test
    void theTextIsCleanedAndTagsStay() {
        assertEquals("\u001B[32m<info>x</info> [2K\u200D\u200F y\u001B[0m" + END,
                printed("<info>x</info> \u001B[2K\u202E\u2066\u200D\u200F\ty",
                        LineStyle.INFO, true));
    }

    @Test
    void oneCallWritesOneWholeLine() {
        RecordingWriter writer = new RecordingWriter();

        StyledLines.print("a\nb", LineStyle.INFO, true, writer);

        assertEquals(Arrays.asList("\u001B[32ma\u001B[0m", "\u001B[32mb\u001B[0m"),
                writer.lines);
    }

    @Test
    void nullArgumentsAreRefused() {
        PrintWriter writer = new PrintWriter(new StringWriter());

        assertThrows(NullPointerException.class,
                () -> StyledLines.print(null, LineStyle.INFO, false, writer));
        assertThrows(NullPointerException.class,
                () -> StyledLines.print("a", null, false, writer));
        assertThrows(NullPointerException.class,
                () -> StyledLines.print("a", LineStyle.INFO, false, null));
    }

    private static final class RecordingWriter extends PrintWriter {

        private final List<String> lines = new ArrayList<>();

        RecordingWriter() {
            super(new StringWriter());
        }

        @Override
        public void println(String line) {
            lines.add(line);
        }
    }
}
