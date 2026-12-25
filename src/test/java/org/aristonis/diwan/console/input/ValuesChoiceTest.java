// --- about start ---
// desc: Tests Values.choice: the words of the constants, exact matching, a Turkish default
//   locale, bad definitions, copies and leaks.
// outline: ValuesChoiceTest
// --- about end ---
package org.aristonis.diwan.console.input;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.io.PrintWriter;
import java.io.StringWriter;
import java.util.List;
import java.util.Locale;
import org.aristonis.diwan.console.exception.BadDefinitionReason;
import org.aristonis.diwan.console.exception.DiwanConsoleBadDefinitionException;
import org.aristonis.diwan.console.internal.ListChecks;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.function.Executable;
import org.junit.jupiter.api.parallel.ResourceLock;
import org.junit.jupiter.api.parallel.Resources;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class ValuesChoiceTest {

    private enum Color {
        BRIGHT_RED {
            @Override
            public String toString() {
                return "zqxsecret";
            }
        },
        DARK_BLUE,
        LIGHT_PINK
    }

    private enum LeadingUnderscore { _X }

    private enum TrailingUnderscore { X_ }

    private enum DoubleUnderscore { A__B }

    private enum SameWords { AB, ab }

    @Test
    void readsEachConstantByItsWord() throws Exception {
        ValueType<Color> type =
                Values.choice(Color.DARK_BLUE, Color.LIGHT_PINK, Color.BRIGHT_RED);

        assertEquals("choice", type.label());
        assertEquals(List.of("dark-blue", "light-pink", "bright-red"), type.words());
        assertSame(Color.DARK_BLUE, type.read("dark-blue"));
        assertSame(Color.LIGHT_PINK, type.read("light-pink"));
        assertSame(Color.BRIGHT_RED, type.read("bright-red"));
    }

    @Test
    @ResourceLock(Resources.LOCALE)
    void wordsAreTheSameUnderATurkishDefaultLocale() throws Exception {
        Locale previous = Locale.getDefault();
        try {
            Locale.setDefault(Locale.forLanguageTag("tr-TR"));

            ValueType<Color> type =
                    Values.choice(Color.DARK_BLUE, Color.LIGHT_PINK, Color.BRIGHT_RED);

            assertEquals(List.of("dark-blue", "light-pink", "bright-red"), type.words());
            assertSame(Color.LIGHT_PINK, type.read("light-pink"));
        } finally {
            Locale.setDefault(previous);
        }
    }

    @ParameterizedTest
    @ValueSource(strings = {"DARK_BLUE", "DARK-BLUE", "Dark-Blue", "dark_blue", "dar\u212A-blue",
            "l\u0131ght-p\u0131nk", "dark-blue\n", " dark-blue", "dark", ""})
    void refusesEveryOtherText(String text) {
        ValueType<Color> type = Values.choice(Color.DARK_BLUE, Color.LIGHT_PINK);

        assertThrows(IllegalArgumentException.class, () -> type.read(text));
    }

    @Test
    void refusesTheWordOfAConstantThatWasNotPassed() {
        ValueType<Color> type = Values.choice(Color.DARK_BLUE, Color.LIGHT_PINK);

        assertThrows(IllegalArgumentException.class, () -> type.read("bright-red"));
    }

    @Test
    void theRefusalNeverHoldsTheTypedText() {
        ValueType<Color> type = Values.choice(Color.DARK_BLUE);

        IllegalArgumentException refused =
                assertThrows(IllegalArgumentException.class, () -> type.read("zqxsecret"));

        assertEquals("not one of the allowed words", refused.getMessage());
        assertNull(refused.getCause());
        assertEquals(0, refused.getSuppressed().length);
        StringWriter trace = new StringWriter();
        refused.printStackTrace(new PrintWriter(trace));
        assertFalse(trace.toString().contains("zqxsecret"), trace.toString());
    }

    @Test
    void noConstantsIsABadDefinition() {
        assertBadChoice(() -> Values.<Color>choice());
    }

    @Test
    void aNullConstantIsABadDefinition() {
        assertBadChoice(() -> Values.choice(Color.DARK_BLUE, null));
    }

    @Test
    void aConstantWhoseWordIsNoInputNameIsABadDefinition() {
        assertBadChoice(() -> Values.choice(LeadingUnderscore._X));
        assertBadChoice(() -> Values.choice(TrailingUnderscore.X_));
        assertBadChoice(() -> Values.choice(DoubleUnderscore.A__B));
    }

    @Test
    void twoEqualWordsAreABadDefinition() {
        assertBadChoice(() -> Values.choice(SameWords.AB, SameWords.ab));
        assertBadChoice(() -> Values.choice(Color.DARK_BLUE, Color.DARK_BLUE));
    }

    @Test
    void changingTheArrayAfterwardsChangesNothing() throws Exception {
        Color[] constants = {Color.DARK_BLUE, Color.LIGHT_PINK};
        ValueType<Color> type = Values.choice(constants);

        constants[0] = Color.BRIGHT_RED;
        constants[1] = null;

        assertEquals(List.of("dark-blue", "light-pink"), type.words());
        assertSame(Color.DARK_BLUE, type.read("dark-blue"));
        assertThrows(IllegalArgumentException.class, () -> type.read("bright-red"));
    }

    @Test
    void theWordListRefusesChanges() {
        List<String> words = Values.choice(Color.DARK_BLUE, Color.LIGHT_PINK).words();
        assertEquals(List.of("dark-blue", "light-pink"), words);

        ListChecks.assertRefusesEveryChange(words, "x");
    }

    private static void assertBadChoice(Executable definition) {
        DiwanConsoleBadDefinitionException error =
                assertThrows(DiwanConsoleBadDefinitionException.class, definition);

        assertEquals(BadDefinitionReason.BAD_CHOICE, error.reason());
        assertEquals("choice", error.name());
    }
}
