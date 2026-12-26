// --- about start ---
// desc: Tests what counts as a line break when a text is joined into one line or split.
// outline: LineBreaksTest
// --- about end ---
package org.aristonis.diwan.console.internal.text;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.Arrays;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class LineBreaksTest {

    @ParameterizedTest
    @ValueSource(strings = {
        "\r\n", "\n", "\r", "\u000B", "\f", "\u0085", "\u2028", "\u2029",
    })
    void eachKindOfBreakIsOneSpaceOrOneNewLine(String lineBreak) {
        String text = "a" + lineBreak + "b";

        assertEquals("a b", LineBreaks.oneLine(text));
        assertEquals(Arrays.asList("a", "b"), LineBreaks.lines(text));
    }

    @Test
    void emptyLinesInsideStayAndThoseAtTheEndAreLeftOut() {
        assertEquals(Arrays.asList("a", "", "b"), LineBreaks.lines("a\n\nb\n\n"));
        assertEquals("a  b  ", LineBreaks.oneLine("a\n\nb\n\n"));
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "\r\n", "\n", "\r", "\u000B", "\f", "\u0085", "\u2028", "\u2029",
    })
    void allLinesSplitAtEachKindOfBreak(String lineBreak) {
        assertEquals(Arrays.asList("a", "b"), LineBreaks.allLines("a" + lineBreak + "b"));
    }

    @Test
    void allLinesKeepEveryEmptyLine() {
        assertEquals(Arrays.asList("", "a", "", "b", "", ""),
                LineBreaks.allLines("\na\n\nb\n\n"));
        assertEquals(Arrays.asList(""), LineBreaks.allLines(""));
    }

    @Test
    void theLinesCannotBeChanged() {
        assertThrows(UnsupportedOperationException.class,
                () -> LineBreaks.lines("a\nb").set(0, "c"));
        assertThrows(UnsupportedOperationException.class,
                () -> LineBreaks.allLines("a\nb").set(0, "c"));
    }

    @Test
    void nullIsRefused() {
        assertThrows(NullPointerException.class, () -> LineBreaks.oneLine(null));
        assertThrows(NullPointerException.class, () -> LineBreaks.lines(null));
        assertThrows(NullPointerException.class, () -> LineBreaks.allLines(null));
    }
}
