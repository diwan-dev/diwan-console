// --- about start ---
// desc: Tests how many columns a text takes on a screen.
// outline: CharacterWidthTest
// --- about end ---
package org.aristonis.diwan.console.internal.style;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class CharacterWidthTest {

    @ParameterizedTest
    @CsvSource({
        "abc, 3",
        "\u65E5\u672C, 4",
        "\uD840\uDC00, 2",
        "\u3072, 2",
        "\u30AB, 2",
        "\u30B3\u30FC, 4",
        "\uD55C, 2",
        "\uFF21, 2",
        "\uFFE5, 2",
        "\u3002, 2",
        "\u300C\u300D, 4",
        "\u303F, 1",
        "\uFFA1, 1",
        "\uFF71, 1",
        "\uFF61, 1",
        "\uFF70, 1",
        "\uFF9F, 1",
        "\u2705, 2",
        "\u274C, 2",
        "\u2B50, 2",
        "\u26A1, 2",
        "\u2713, 1",
        "\u2500, 1",
        "\uD83C\uDC04, 2",
        "\uD83C\uDD95, 2",
        "\uD83C\uDD90, 1",
        "\u1112\u1161\u11AB, 2",
        "\uD83C\uDF00, 2",
        "\uD83D\uDE00, 2",
        "\uD83E\uDEFF, 2",
        "\uD83C\uDEFF, 1",
        "\uD83E\uDF00, 1",
    })
    void wideCharactersCountTwoAndTheOthersOne(String text, int width) {
        assertEquals(width, CharacterWidth.of(text));
    }

    @Test
    void vowelMarksTakeNoColumn() {
        assertEquals(5, CharacterWidth.of(
                "\u0645\u064E\u0631\u0652\u062D\u064E\u0628\u064B\u0627"));
    }

    @Test
    void marksAndFormatCharactersTakeNoColumn() {
        assertEquals(4, CharacterWidth.of("\uD83D\uDC69\u200D\uD83D\uDCBB"));
        assertEquals(1, CharacterWidth.of("\u2744\uFE0E"));
        // An enclosing mark and a mark inside the Kana block.
        assertEquals(1, CharacterWidth.of("a\u20DD"));
        assertEquals(2, CharacterWidth.of("\u304B\u3099"));
    }

    @Test
    void aSpacingMarkTakesAColumnOfItsOwn() {
        assertEquals(2, CharacterWidth.of("\u0915\u093E"));
    }

    @Test
    void anEmptyTextTakesNoColumn() {
        assertEquals(0, CharacterWidth.of(""));
    }
}
