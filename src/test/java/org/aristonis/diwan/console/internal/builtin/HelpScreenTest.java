// --- about start ---
// desc: Tests the exact text of the help of a command, the defaults it shows and leaves out, and
//   what a failing value type of a client does to it.
// outline: HelpScreenTest, screen, lines, optionScreen, failing, sneaky
// --- about end ---
package org.aristonis.diwan.console.internal.builtin;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTimeoutPreemptively;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.io.PrintWriter;
import java.io.StringWriter;
import java.math.BigDecimal;
import java.time.Duration;
import java.util.List;
import java.util.Locale;
import org.aristonis.diwan.console.CommandSpec;
import org.aristonis.diwan.console.input.Argument;
import org.aristonis.diwan.console.input.Option;
import org.aristonis.diwan.console.input.ValueType;
import org.aristonis.diwan.console.input.Values;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.parallel.ResourceLock;
import org.junit.jupiter.api.parallel.Resources;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class HelpScreenTest {

    private enum Color { RED, DARK_BLUE }

    private enum Day { MONDAY, FRIDAY }

    private enum Level { INFO, DEBUG }

    /** A value of a client whose toString gives the word it was read from. */
    private record Code(String word) {

        @Override
        public String toString() {
            return word;
        }
    }

    private static String screen(CommandSpec spec) {
        StringWriter text = new StringWriter();
        HelpScreen.print(spec, new PrintWriter(text));
        return text.toString();
    }

    private static String lines(String... lines) {
        StringBuilder text = new StringBuilder();
        for (String line : lines) {
            text.append(line).append(System.lineSeparator());
        }
        return text.toString();
    }

    private static <T> String optionScreen(ValueType<T> type, T defaultValue) {
        return screen(CommandSpec.of("run").input(Option.value("v", type, defaultValue)));
    }

    private static String optionLines(String row) {
        return lines("Usage:", "  run [options]", "", "Options:", row);
    }

    private static CommandSpec prune() {
        return CommandSpec.of("users:prune")
                .description("Delete old users")
                .alias("prune")
                .example("users:prune 60 --dry-run")
                .help("Deletes for good.\n\nAsk first.")
                .input(
                        Argument.value("days", Values.integer(), 30).description("Age in days"),
                        Argument.list("file", Values.text()).description("Files to read"),
                        Option.flag("dry-run").shortName('d')
                                .description("Only show what would go"),
                        Option.value("color", Values.choice(Color.RED, Color.DARK_BLUE),
                                Color.RED),
                        Option.list("tag", Values.text()).description("Tags"));
    }

    private static String pruneScreen() {
        return lines(
                "Description:",
                "  Delete old users",
                "",
                "Usage:",
                "  users:prune [options] [--] [<days>] [<file>...]",
                "",
                "Arguments:",
                "  days  Age in days [default: 30]",
                "  file  Files to read",
                "",
                "Options:",
                "  -d, --dry-run      Only show what would go",
                "      --color=COLOR  One of: red, dark-blue [default: red]",
                "      --tag=TAG      Tags (can be given more than once)",
                "",
                "Aliases:",
                "  prune",
                "",
                "Examples:",
                "  users:prune 60 --dry-run",
                "",
                "Help:",
                "  Deletes for good.",
                "",
                "  Ask first.");
    }

    @Test
    void everySectionIsWrittenInOrder() {
        assertEquals(pruneScreen(), screen(prune()));
    }

    @ParameterizedTest
    @ValueSource(strings = {"ar-EG", "de-DE", "tr-TR"})
    @ResourceLock(Resources.LOCALE)
    void theScreenIsTheSameUnderAnotherDefaultLocale(String tag) {
        Locale before = Locale.getDefault();
        try {
            Locale.setDefault(Locale.forLanguageTag(tag));

            assertEquals(pruneScreen(), screen(prune()));
        } finally {
            Locale.setDefault(before);
        }
    }

    @Test
    @ResourceLock(Resources.LOCALE)
    void placeholderAndChoiceWordDoNotFollowATurkishLocale() {
        Locale before = Locale.getDefault();
        try {
            Locale.setDefault(Locale.forLanguageTag("tr-TR"));
            CommandSpec spec = CommandSpec.of("run").input(Option.value(
                    "limit", Values.choice(Level.INFO, Level.DEBUG), Level.INFO));

            assertEquals(optionLines("      --limit=LIMIT  One of: info, debug [default: info]"),
                    screen(spec));
        } finally {
            Locale.setDefault(before);
        }
    }

    @Test
    void aCommandWithANameOnlyHasTheUsageSectionAlone() {
        assertEquals(lines("Usage:", "  up"), screen(CommandSpec.of("up")));
    }

    @Test
    void aRequiredArgumentStandsWithoutBracketsAndNeedsNoDashes() {
        CommandSpec spec = CommandSpec.of("greet").input(
                Argument.required("who", Values.text()),
                Argument.optional("title", Values.text()));

        assertEquals(lines(
                "Usage:",
                "  greet <who> [<title>]",
                "",
                "Arguments:",
                "  who",
                "  title"), screen(spec));
    }

    @Test
    void lineBreaksAreIndentedInTheDescriptionAndJoinedInARow() {
        CommandSpec spec = CommandSpec.of("run")
                .description("First line\r\nSecond line")
                .input(Option.flag("all").description("Every\none"));

        assertEquals(lines(
                "Description:",
                "  First line",
                "  Second line",
                "",
                "Usage:",
                "  run [options]",
                "",
                "Options:",
                "      --all  Every one"), screen(spec));
    }

    @Test
    void aUnicodeLineSeparatorBreaksATextBlockAndIsASpaceInARowOrAnExample() {
        CommandSpec spec = CommandSpec.of("run")
                .description("First line\u2028Second line")
                .input(Option.flag("all").description("Every\u2028one"))
                .example("run\u2028--all");

        assertEquals(lines(
                "Description:",
                "  First line",
                "  Second line",
                "",
                "Usage:",
                "  run [options]",
                "",
                "Options:",
                "      --all  Every one",
                "",
                "Examples:",
                "  run --all"), screen(spec));
    }

    @Test
    void anEmptyTextDefaultIsShownAsTwoQuotes() {
        assertEquals(optionLines("      --v=V  [default: \"\"]"),
                optionScreen(Values.text(), ""));
    }

    @Test
    void aChoiceDefaultIsSpelledWithItsWord() {
        assertEquals(optionLines("      --v=V  One of: monday, friday [default: monday]"),
                optionScreen(Values.choice(Day.MONDAY, Day.FRIDAY), Day.MONDAY));
    }

    @Test
    void aDefaultOfAClientTypeThatReadsBackIsShown() {
        assertEquals(optionLines("      --v=V  [default: ab]"),
                optionScreen(Values.of("code", Code::new), new Code("ab")));
    }

    @Test
    void aDefaultOfAClientTypeThatDoesNotReadBackIsLeftOut() {
        ValueType<Code> type = Values.of("code", text -> new Code(text + "x"));

        assertEquals(optionLines("      --v=V"), optionScreen(type, new Code("ab")));
    }

    @Test
    void aDecimalIsShownAsWritten() {
        assertEquals(optionLines("      --v=V  [default: 1.50]"),
                optionScreen(Values.decimal(), new BigDecimal("1.50")));
    }

    @ParameterizedTest
    @ValueSource(strings = {"0.0000001", "1E+999999999", "1E-999999999"})
    void aDecimalThatCannotBeTypedIsLeftOutAtOnce(String decimal) {
        String screen = assertTimeoutPreemptively(Duration.ofSeconds(10),
                () -> optionScreen(Values.decimal(), new BigDecimal(decimal)));

        assertEquals(optionLines("      --v=V"), screen);
    }

    private static ValueType<String> failing(Throwable inWords, Throwable inRead) {
        return new ValueType<String>() {
            @Override
            public String label() {
                return "failing";
            }

            @Override
            public String read(String text) throws Exception {
                if (inRead != null) {
                    throw HelpScreenTest.<RuntimeException>sneaky(inRead);
                }
                return text;
            }

            @Override
            public List<String> words() {
                if (inWords != null) {
                    throw HelpScreenTest.<RuntimeException>sneaky(inWords);
                }
                return List.of();
            }
        };
    }

    // Lets a test throw a checked exception from a method that does not declare one.
    @SuppressWarnings("unchecked")
    private static <E extends Throwable> E sneaky(Throwable failure) throws E {
        throw (E) failure;
    }

    @Test
    void aTypeThatFailsToReadLosesOnlyItsDefault() {
        for (Exception failure : List.of(
                new IllegalStateException("zqxsecret"), new IOException("zqxsecret"))) {
            assertEquals(optionLines("      --v=V"),
                    optionScreen(failing(null, failure), "ab"));
        }
    }

    @Test
    void aTypeThatFailsToGiveItsWordsCountsAsHavingNone() {
        assertEquals(optionLines("      --v=V  [default: ab]"),
                optionScreen(failing(new IllegalStateException("zqxsecret"), null), "ab"));
    }

    @Test
    void aDefaultWhoseToStringFailsIsLeftOut() {
        Object value = new Object() {
            @Override
            public String toString() {
                throw new IllegalStateException("zqxsecret");
            }
        };

        assertEquals(optionLines("      --v=V"),
                optionScreen(Values.of("thing", text -> value), value));
    }

    @Test
    void anInterruptWhileReadingSetsTheFlagAgain() {
        String screen = optionScreen(failing(null, new InterruptedException()), "ab");

        assertTrue(Thread.interrupted());
        assertEquals(optionLines("      --v=V"), screen);
    }

    @Test
    void anInterruptWhileAskingForWordsSetsTheFlagAgain() {
        String screen = optionScreen(failing(new InterruptedException(), null), "ab");

        assertTrue(Thread.interrupted());
        assertEquals(optionLines("      --v=V  [default: ab]"), screen);
    }

    @Test
    void anErrorFromAClientTypePasses() {
        AssertionError inRead = new AssertionError("read");
        AssertionError inWords = new AssertionError("words");

        assertSame(inRead, assertThrows(AssertionError.class,
                () -> optionScreen(failing(null, inRead), "ab")));
        assertSame(inWords, assertThrows(AssertionError.class,
                () -> optionScreen(failing(inWords, null), "ab")));
    }
}
