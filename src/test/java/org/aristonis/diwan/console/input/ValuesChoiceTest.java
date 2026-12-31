// --- about start ---
// desc: Tests Values.choice: the words of the constants, exact matching, a Turkish default
//   locale, bad definitions, copies, leaks and the default of a choice input.
// outline: ValuesChoiceTest
// --- about end ---
package org.aristonis.diwan.console.input;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.fail;

import java.io.PrintWriter;
import java.io.StringWriter;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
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

    private enum Severity { INFO, DEBUG }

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
        assertBadChoice("", () -> Values.<Color>choice());
    }

    @Test
    void aNullConstantIsABadDefinition() {
        assertBadChoice("Color", () -> Values.choice(Color.DARK_BLUE, null));
        assertBadChoice("", () -> Values.<Color>choice((Color) null));
    }

    @Test
    void aConstantWhoseWordIsNoInputNameIsABadDefinition() {
        assertBadChoice("LeadingUnderscore", () -> Values.choice(LeadingUnderscore._X));
        assertBadChoice("TrailingUnderscore", () -> Values.choice(TrailingUnderscore.X_));
        assertBadChoice("DoubleUnderscore", () -> Values.choice(DoubleUnderscore.A__B));
    }

    @Test
    void twoEqualWordsAreABadDefinition() {
        assertBadChoice("SameWords", () -> Values.choice(SameWords.AB, SameWords.ab));
        assertBadChoice("Color", () -> Values.choice(Color.DARK_BLUE, Color.DARK_BLUE));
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

    @Test
    void anOfferedConstantIsAcceptedAsTheDefault() {
        ValueType<Color> type = Values.choice(Color.DARK_BLUE, Color.BRIGHT_RED);

        Option<Color> option = Option.value("color", type, Color.BRIGHT_RED);
        Argument<Color> argument = Argument.value("color", type, Color.DARK_BLUE);

        assertEquals(Optional.of(Color.BRIGHT_RED), option.defaultValue());
        assertEquals(Optional.of(Color.DARK_BLUE), argument.defaultValue());
    }

    @Test
    void anOptionDefaultThatIsNotOfferedIsABadDefinition() {
        ValueType<Color> type = Values.choice(Color.DARK_BLUE, Color.LIGHT_PINK);

        assertBadDefault("color", BadDefinitionReason.DEFAULT_NOT_OFFERED,
                () -> Option.value("color", type, Color.BRIGHT_RED));
    }

    @Test
    void anArgumentDefaultThatIsNotOfferedIsABadDefinition() {
        ValueType<Color> type = Values.choice(Color.DARK_BLUE, Color.LIGHT_PINK);

        assertBadDefault("color", BadDefinitionReason.DEFAULT_NOT_OFFERED,
                () -> Argument.value("color", type, Color.BRIGHT_RED));
    }

    @Test
    void aNullDefaultOfAChoiceKeepsItsOwnReason() {
        ValueType<Color> type = Values.choice(Color.DARK_BLUE);

        assertBadDefault("color", BadDefinitionReason.NULL_DEFAULT,
                () -> Option.value("color", type, null));
        assertBadDefault("color", BadDefinitionReason.NULL_DEFAULT,
                () -> Argument.value("color", type, null));
    }

    @Test
    void aTypeOfTheClientIsNotAskedAboutTheDefault() {
        ValueType<Color> type = new ValueType<Color>() {
            @Override
            public String label() {
                return "color";
            }

            @Override
            public Color read(String text) {
                return fail("read at definition time");
            }

            @Override
            public List<String> words() {
                return fail("words asked at definition time");
            }
        };

        Option<Color> option = Option.value("color", type, Color.BRIGHT_RED);
        Argument<Color> argument = Argument.value("color", type, Color.BRIGHT_RED);

        assertEquals(Optional.of(Color.BRIGHT_RED), option.defaultValue());
        assertEquals(Optional.of(Color.BRIGHT_RED), argument.defaultValue());
    }

    @Test
    @ResourceLock(Resources.LOCALE)
    void theDefaultIsCheckedTheSameUnderATurkishDefaultLocale() throws Exception {
        Locale previous = Locale.getDefault();
        try {
            Locale.setDefault(Locale.forLanguageTag("tr-TR"));
            ValueType<Severity> type = Values.choice(Severity.INFO);

            Option<Severity> option = Option.value("level", type, Severity.INFO);

            assertEquals(Optional.of(Severity.INFO), option.defaultValue());
            assertSame(Severity.INFO, type.read("info"));
            assertBadDefault("level", BadDefinitionReason.DEFAULT_NOT_OFFERED,
                    () -> Option.value("level", type, Severity.DEBUG));
        } finally {
            Locale.setDefault(previous);
        }
    }

    private static void assertBadDefault(
            String name, BadDefinitionReason reason, Executable definition) {
        DiwanConsoleBadDefinitionException error =
                assertThrows(DiwanConsoleBadDefinitionException.class, definition);

        assertEquals(reason, error.reason());
        assertEquals(name, error.name());
    }

    private static void assertBadChoice(String name, Executable definition) {
        DiwanConsoleBadDefinitionException error =
                assertThrows(DiwanConsoleBadDefinitionException.class, definition);

        assertEquals(BadDefinitionReason.BAD_CHOICE, error.reason());
        assertEquals(name, error.name());
    }
}
