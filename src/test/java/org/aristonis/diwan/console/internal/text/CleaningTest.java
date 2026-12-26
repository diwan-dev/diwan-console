// --- about start ---
// desc: Tests what is removed from a text before it is shown, and what stays.
// outline: CleaningTest
// --- about end ---
package org.aristonis.diwan.console.internal.text;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.Arrays;
import java.util.Collections;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class CleaningTest {

    @ParameterizedTest
    @ValueSource(strings = {
        "\u0000", "\u0007", "\b", "\u001B", "\u001C", "\u001F", "\u007F", "\u0080", "\u009B",
        "\u009F", "\u202A", "\u202B", "\u202C", "\u202D", "\u202E", "\u2066", "\u2067",
        "\u2068", "\u2069",
    })
    void controlAndDirectionOverrideCharactersAreRemoved(String removed) {
        assertEquals(Collections.singletonList("ab"), Cleaning.lines("a" + removed + "b"));
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "\u200D", "\u200E", "\u200F", "\u061C", "\u202F", "\u2065", "\u206A", "\u00A0",
    })
    void charactersThatTextNeedsStay(String kept) {
        assertEquals(Collections.singletonList("a" + kept + "b"),
                Cleaning.lines("a" + kept + "b"));
    }

    @Test
    void tagsAndPercentSignsAreShownAsWritten() {
        assertEquals(Collections.singletonList("<info>100%</info> %s"),
                Cleaning.lines("<info>100%</info> %s"));
    }

    @Test
    void aTabBecomesOneSpace() {
        assertEquals(Collections.singletonList("a  b"), Cleaning.lines("a\t\tb"));
    }

    @Test
    void theTextIsSplitFirstAndEachPartIsCleaned() {
        assertEquals(Arrays.asList("a", "b", "c", "", ""),
                Cleaning.lines("a\r\nb\u001B\u0085c\n\u202E\n"));
    }

    @Test
    void anEmptyTextIsOneEmptyLine() {
        assertEquals(Collections.singletonList(""), Cleaning.lines(""));
    }

    @Test
    void theLinesCannotBeChanged() {
        assertThrows(UnsupportedOperationException.class,
                () -> Cleaning.lines("a\nb").set(0, "c"));
    }

    @Test
    void nullIsRefused() {
        assertThrows(NullPointerException.class, () -> Cleaning.lines(null));
    }
}
