// --- about start ---
// desc: Tests the wrong-input errors of TokenReader: reason, inputs and position, which error
//   wins, words near the level words, failing value types, missing arguments that are not asked
//   for and that no typed word is kept.
// outline: TokenReaderErrorTest, FailingType, assertWrong, assertHoldsNoSecret
// --- about end ---
package org.aristonis.diwan.console.internal.token;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.params.provider.Arguments.arguments;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;
import java.util.stream.Stream;
import org.aristonis.diwan.console.CommandSpec;
import org.aristonis.diwan.console.exception.DiwanConsoleWrongInputException;
import org.aristonis.diwan.console.exception.WrongInputReason;
import org.aristonis.diwan.console.input.Argument;
import org.aristonis.diwan.console.input.Option;
import org.aristonis.diwan.console.input.ValueType;
import org.aristonis.diwan.console.input.Values;
import org.aristonis.diwan.console.internal.LeakChecks;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

class TokenReaderErrorTest {

    private static final String SECRET = "zqxsecret";
    private static final String PREFIX = "diwan.console.WRONG_INPUT: ";

    private enum Colour {
        RED, DARK_BLUE, GREEN
    }

    /** A client type whose read fails and whose label and words behave as the case asks. */
    private record FailingType(Supplier<String> labelText, Supplier<List<String>> wordList)
            implements ValueType<String> {

        @Override
        public String label() {
            return labelText.get();
        }

        @Override
        public List<String> words() {
            return wordList.get();
        }

        @Override
        public String read(String text) {
            throw new IllegalStateException(text);
        }
    }

    private static final CommandSpec SPEC =
            CommandSpec.of("prune")
                    .input(
                            Argument.required("target", Values.text()),
                            Option.flag("dry-run").shortName('d'),
                            Option.flag("extra").shortName('x'),
                            Option.value("days", Values.integer(), 30).shortName('y'),
                            Option.value("limit", Values.integer(), 10).shortName('l'),
                            Option.optional("note", Values.text()),
                            Option.optional("colour", Values.choice(Colour.values())));

    @Test
    void aWordWithALostCharacterIsRefusedWhereverItStands() {
        assertPlain(WrongInputReason.LOST_CHARACTER, 1, "a\uFFFD");
        assertPlain(WrongInputReason.LOST_CHARACTER, 1, "--no\uFFFDte");
        assertPlain(WrongInputReason.LOST_CHARACTER, 2, "--", "\uFFFD");
        assertPlain(WrongInputReason.LOST_CHARACTER, 2, "--note", "a\uFFFD");
        assertPlain(WrongInputReason.LOST_CHARACTER, 2, "--note", "-\uFFFD");
        assertPlain(WrongInputReason.LOST_CHARACTER, 1, "-d\uFFFD");
    }

    @Test
    void anUndeclaredLongNameIsAnUnknownOption() {
        assertPlain(WrongInputReason.UNKNOWN_OPTION, 1, "--nope");
        assertPlain(WrongInputReason.UNKNOWN_OPTION, 1, "--=v");
        assertPlain(WrongInputReason.UNKNOWN_OPTION, 1, "---x");
        assertPlain(WrongInputReason.UNKNOWN_OPTION, 1, "--Days=1");
        assertPlain(WrongInputReason.UNKNOWN_OPTION, 1, "--limit\n=5");
        assertPlain(WrongInputReason.UNKNOWN_OPTION, 1, "--limit\r");
    }

    @Test
    void aVeryLongWordIsAnUnknownOption() {
        String word = "--" + "a-".repeat(49_999);
        assertEquals(100_000, word.length());

        assertPlain(WrongInputReason.UNKNOWN_OPTION, 1, word);
    }

    @Test
    void anUndeclaredShortNameIsAnUnknownOption() {
        assertPlain(WrongInputReason.UNKNOWN_OPTION, 1, "-5");
        assertPlain(WrongInputReason.UNKNOWN_OPTION, 1, "-D");
        assertPlain(WrongInputReason.UNKNOWN_OPTION, 2, "a", "-=");
    }

    @Test
    void moreThanOneCharacterAfterOneDashIsJoinedShortOptions() {
        assertPlain(WrongInputReason.JOINED_SHORT_OPTIONS, 1, "-dx");
        assertPlain(WrongInputReason.JOINED_SHORT_OPTIONS, 1, "-y5");
        assertPlain(WrongInputReason.JOINED_SHORT_OPTIONS, 1, "-y=5");
        assertPlain(WrongInputReason.JOINED_SHORT_OPTIONS, 1, "-ab");
        assertPlain(WrongInputReason.JOINED_SHORT_OPTIONS, 1, "-\uD83D\uDE00");
    }

    @Test
    void aSkippedLevelWordStillCountsInThePosition() {
        assertPlain(WrongInputReason.UNKNOWN_OPTION, 2, "-q", "--nope");
        assertPlain(WrongInputReason.JOINED_SHORT_OPTIONS, 3, "-vv", "--verbose", "-dx");
        assertPlain(WrongInputReason.TOO_MANY_ARGUMENTS, 3, "a", "-vvv", "b");
        assertWrong(WrongInputReason.BAD_VALUE, "days", 2, "-v", "--days=abc");
        assertWrong(WrongInputReason.MISSING, "target", 0, "-v", "--quiet");
    }

    @Test
    void aWordThatOnlyLooksLikeALevelWordStaysWrong() {
        assertPlain(WrongInputReason.UNKNOWN_OPTION, 1, "--verbose=2");
        assertPlain(WrongInputReason.UNKNOWN_OPTION, 1, "--quiet=1");
        assertPlain(WrongInputReason.UNKNOWN_OPTION, 1, "--vv");
        assertPlain(WrongInputReason.UNKNOWN_OPTION, 1, "--silent");
        assertPlain(WrongInputReason.UNKNOWN_OPTION, 1, "-N");
        assertPlain(WrongInputReason.UNKNOWN_OPTION, 1, "--no-interaction=1");
        assertPlain(WrongInputReason.UNKNOWN_OPTION, 1, "-Q");
        assertPlain(WrongInputReason.JOINED_SHORT_OPTIONS, 1, "-q\n");
        assertPlain(WrongInputReason.JOINED_SHORT_OPTIONS, 1, "-qv");
        assertPlain(WrongInputReason.JOINED_SHORT_OPTIONS, 1, "-vvvv");
    }

    @Test
    void theHelpAndVersionWordsAreUnknownOptions() {
        assertPlain(WrongInputReason.UNKNOWN_OPTION, 1, "--help");
        assertPlain(WrongInputReason.UNKNOWN_OPTION, 1, "-h");
        assertPlain(WrongInputReason.UNKNOWN_OPTION, 1, "--version");
        assertPlain(WrongInputReason.UNKNOWN_OPTION, 1, "-V");
    }

    @Test
    void aLevelWordIsNeverTheValueOfAnOption() {
        assertWrong(WrongInputReason.VALUE_NEEDS_EQUALS, "days", 2, "--days", "-q");
        assertWrong(WrongInputReason.VALUE_NEEDS_EQUALS, "note", 2, "--note", "-vv");
        assertWrong(WrongInputReason.VALUE_MISSING, "note", 1, "--note", "--verbose");
    }

    @Test
    void anArgumentWithNoFreePlaceIsTooMany() {
        assertPlain(WrongInputReason.TOO_MANY_ARGUMENTS, 2, "a", "b");
        assertPlain(WrongInputReason.TOO_MANY_ARGUMENTS, 2, "a", "-");
        assertPlain(WrongInputReason.TOO_MANY_ARGUMENTS, 2, "a", "");
        assertPlain(WrongInputReason.TOO_MANY_ARGUMENTS, 3, "a", "--", "--");
    }

    @Test
    void aFlagWithAnEqualsPartIsRefused() {
        assertWrong(WrongInputReason.VALUE_NOT_EXPECTED, "dry-run", 1, "--dry-run=true");
        assertWrong(WrongInputReason.VALUE_NOT_EXPECTED, "dry-run", 1, "--dry-run=");
    }

    @Test
    void anOptionWithoutItsValueIsReportedAtTheOptionWord() {
        assertWrong(WrongInputReason.VALUE_MISSING, "days", 2, "a", "--days");
        assertWrong(WrongInputReason.VALUE_MISSING, "days", 1, "-y");
        assertWrong(WrongInputReason.VALUE_MISSING, "days", 1, "--days", "--", "5");
        assertWrong(WrongInputReason.VALUE_MISSING, "days", 1, "--days", "--dry-run");
        assertWrong(WrongInputReason.VALUE_MISSING, "note", 1, "--note", "--\uFFFD");
    }

    @Test
    void aNextWordWithOneDashNeedsTheEqualsForm() {
        assertWrong(WrongInputReason.VALUE_NEEDS_EQUALS, "limit", 2, "--limit", "-5");
        assertWrong(WrongInputReason.VALUE_NEEDS_EQUALS, "note", 2, "--note", "-");
        assertWrong(WrongInputReason.VALUE_NEEDS_EQUALS, "days", 2, "--days", "-d");
    }

    @Test
    void theMessageForADashValueNamesTheLongFormWhenTheShortOneWasTyped() {
        DiwanConsoleWrongInputException error =
                assertWrong(WrongInputReason.VALUE_NEEDS_EQUALS, "limit", 2, "-l", "-5");

        assertEquals(
                PREFIX + "a value of input limit at position 2 starts with a dash,"
                        + " write it as --limit=VALUE",
                error.getMessage());
    }

    @Test
    void aSecondTimeIsRefusedInAnyForm() {
        assertWrong(WrongInputReason.REPEATED, "days", 3, "--days", "5", "--days", "10");
        assertWrong(WrongInputReason.REPEATED, "days", 2, "--days=5", "-y");
        assertWrong(WrongInputReason.REPEATED, "dry-run", 2, "-d", "--dry-run");
        assertWrong(WrongInputReason.REPEATED, "dry-run", 2, "--dry-run", "--dry-run=x");
    }

    @Test
    void aSecondTimeIsRefusedBeforeItsValueIsRead() {
        assertWrong(WrongInputReason.REPEATED, "days", 2, "--days=5", "--days=abc");
    }

    @Test
    void theFirstWrongWordWins() {
        assertWrong(WrongInputReason.BAD_VALUE, "days", 1, "--days=abc", "--nope");
        assertPlain(WrongInputReason.UNKNOWN_OPTION, 1, "--nope", "--days=abc");
        assertPlain(WrongInputReason.JOINED_SHORT_OPTIONS, 1, "-ab", "a\uFFFD");
    }

    @Test
    void aMissingInputIsReportedOnlyAfterEveryWordIsAccepted() {
        assertPlain(WrongInputReason.UNKNOWN_OPTION, 1, "--nope");
        assertWrong(WrongInputReason.MISSING, "target", 0, "--dry-run");
    }

    @Test
    void allMissingInputsComeInOneErrorInDeclaredOrder() {
        CommandSpec spec =
                CommandSpec.of("copy")
                        .input(
                                Argument.required("c", Values.text()),
                                Argument.required("a", Values.text()),
                                Argument.required("b", Values.text()));

        DiwanConsoleWrongInputException error = fail(spec, List.of());

        assertEquals(WrongInputReason.MISSING, error.reason());
        assertEquals(List.of("c", "a", "b"), error.inputs());
        assertEquals(0, error.position());
        assertEquals("copy", error.command());
        assertEquals("", error.causeType());
    }

    @Test
    void aRefusedValueNamesTheInputTheLabelAndTheFailureClass() {
        DiwanConsoleWrongInputException error =
                assertWrong(WrongInputReason.BAD_VALUE, "days", 3, "a", "--days", "abc");

        assertEquals("java.lang.NumberFormatException", error.causeType());
        assertEquals(
                PREFIX + "input days does not accept the value at position 3; expected: integer",
                error.getMessage());
    }

    @Test
    void aRefusedChoiceListsTheWordsInTheirOrder() {
        DiwanConsoleWrongInputException error =
                assertWrong(WrongInputReason.BAD_VALUE, "colour", 1, "--colour=");

        assertEquals(
                PREFIX + "input colour does not accept the value at position 1;"
                        + " expected: one of red, dark-blue, green",
                error.getMessage());
        assertEquals("java.lang.IllegalArgumentException", error.causeType());
    }

    @Test
    void aNullFromAValueTypeIsABadValueWithNoCauseType() {
        CommandSpec spec = specWith(Values.of("ticket", text -> null));

        DiwanConsoleWrongInputException error = fail(spec, List.of(SECRET));

        assertEquals(WrongInputReason.BAD_VALUE, error.reason());
        assertEquals(List.of("ticket"), error.inputs());
        assertEquals(1, error.position());
        assertEquals("", error.causeType());
        assertHoldsNoSecret(error);
    }

    @Test
    void theFailureOfAClientTypeLeavesOnlyItsClassName() {
        ValueType<String> type =
                Values.of(
                        "ticket",
                        text -> {
                            IllegalStateException failure =
                                    new IllegalStateException(
                                            text, new IllegalArgumentException(text));
                            failure.addSuppressed(new UnsupportedOperationException(text));
                            throw failure;
                        });

        DiwanConsoleWrongInputException error = fail(specWith(type), List.of(SECRET));

        assertEquals(WrongInputReason.BAD_VALUE, error.reason());
        assertEquals(List.of("ticket"), error.inputs());
        assertEquals(1, error.position());
        assertEquals("java.lang.IllegalStateException", error.causeType());
        assertEquals(
                PREFIX + "input ticket does not accept the value at position 1; expected: ticket",
                error.getMessage());
        assertHoldsNoSecret(error);
    }

    @ParameterizedTest
    @MethodSource("failingTypes")
    void aClientTypeThatFailsToDescribeItselfIsStillABadValue(
            ValueType<String> type, String expectedEnd) {
        DiwanConsoleWrongInputException error = fail(specWith(type), List.of(SECRET));

        assertEquals(WrongInputReason.BAD_VALUE, error.reason());
        assertEquals(List.of("ticket"), error.inputs());
        assertEquals(1, error.position());
        assertEquals("java.lang.IllegalStateException", error.causeType());
        assertEquals(
                PREFIX + "input ticket does not accept the value at position 1" + expectedEnd,
                error.getMessage());
        assertHoldsNoSecret(error);
    }

    private static Stream<Arguments> failingTypes() {
        Supplier<String> label = () -> "ticket";
        Supplier<String> throwingLabel = () -> {
            throw new IllegalStateException(SECRET);
        };
        Supplier<List<String>> noWords = List::of;
        Supplier<List<String>> throwingWords = () -> {
            throw new IllegalStateException(SECRET);
        };
        return Stream.of(
                arguments(new FailingType(throwingLabel, noWords), ""),
                arguments(new FailingType(label, throwingWords), ""),
                arguments(new FailingType(() -> null, noWords), ""),
                arguments(new FailingType(label, () -> null), "; expected: ticket"));
    }

    @Test
    void anInterruptedValueTypeKeepsTheInterrupt() {
        ValueType<String> type =
                Values.of(
                        "ticket",
                        text -> {
                            throw new InterruptedException(text);
                        });

        try {
            DiwanConsoleWrongInputException error = fail(specWith(type), List.of(SECRET));

            assertEquals(WrongInputReason.BAD_VALUE, error.reason());
            assertEquals(List.of("ticket"), error.inputs());
            assertEquals(1, error.position());
            assertEquals("java.lang.InterruptedException", error.causeType());
            assertTrue(Thread.interrupted());
            assertHoldsNoSecret(error);
        } finally {
            // Clears the flag when an assertion fails first, so no later test inherits it.
            Thread.interrupted();
        }
    }

    @Test
    void anErrorFromAValueTypePassesThrough() {
        AssertionError thrown = new AssertionError("boom");
        ValueType<String> type =
                Values.of(
                        "ticket",
                        text -> {
                            throw thrown;
                        });
        CommandSpec spec = specWith(type);
        List<String> tokens = List.of("a");

        assertSame(thrown, assertThrows(AssertionError.class,
                () -> TokenReader.read(spec, tokens)));
    }

    @Test
    void noReasonKeepsTheTypedWord() {
        assertNoLeak(WrongInputReason.UNKNOWN_OPTION, List.of(), 1, "--" + SECRET);
        assertNoLeak(WrongInputReason.TOO_MANY_ARGUMENTS, List.of(), 2, "a", SECRET);
        assertNoLeak(WrongInputReason.MISSING, List.of("target"), 0, "--note=" + SECRET);
        assertNoLeak(
                WrongInputReason.REPEATED, List.of("note"), 2, "--note=a", "--note=" + SECRET);
        assertNoLeak(
                WrongInputReason.VALUE_NOT_EXPECTED,
                List.of("dry-run"),
                1,
                "--dry-run=" + SECRET);
        assertNoLeak(
                WrongInputReason.VALUE_MISSING, List.of("note"), 1, "--note", "--" + SECRET);
        assertNoLeak(
                WrongInputReason.VALUE_NEEDS_EQUALS, List.of("note"), 2, "--note", "-" + SECRET);
        assertNoLeak(WrongInputReason.JOINED_SHORT_OPTIONS, List.of(), 1, "-d" + SECRET);
        assertNoLeak(WrongInputReason.BAD_VALUE, List.of("days"), 1, "--days=" + SECRET);
        assertNoLeak(WrongInputReason.LOST_CHARACTER, List.of(), 1, SECRET + "\uFFFD");
    }

    @Test
    void anUnknownOptionWinsOverAMissingArgumentAndNothingIsAsked() {
        CommandSpec spec = CommandSpec.of("close").input(asking("id"));
        List<Argument<?>> asked = new ArrayList<>();

        DiwanConsoleWrongInputException error =
                failAsking(spec, recording(asked, "a"), "--nope");

        assertEquals(WrongInputReason.UNKNOWN_OPTION, error.reason());
        assertEquals(List.of(), asked);
    }

    @Test
    void nothingIsAskedWhenOneMissingArgumentHasNoQuestion() {
        CommandSpec spec = CommandSpec.of("close")
                .input(asking("id"), Argument.required("reason", Values.text()));
        List<Argument<?>> asked = new ArrayList<>();

        DiwanConsoleWrongInputException error = failAsking(spec, recording(asked, "a"));

        assertEquals(WrongInputReason.MISSING, error.reason());
        assertEquals(List.of("id", "reason"), error.inputs());
        assertEquals(List.of(), asked);
    }

    @Test
    void theOrderOfTheMissingArgumentsDoesNotMakeOneAskable() {
        CommandSpec spec = CommandSpec.of("close")
                .input(Argument.required("reason", Values.text()), asking("id"));
        List<Argument<?>> asked = new ArrayList<>();

        DiwanConsoleWrongInputException error = failAsking(spec, recording(asked, "a"));

        assertEquals(List.of("reason", "id"), error.inputs());
        assertEquals(List.of(), asked);
    }

    @Test
    void withoutAnyoneToAskTheMissingErrorNamesEveryMissingArgument() {
        CommandSpec spec = CommandSpec.of("close").input(asking("id"), asking("reason"));

        DiwanConsoleWrongInputException error = failAsking(spec, null);

        assertEquals(WrongInputReason.MISSING, error.reason());
        assertEquals(List.of("id", "reason"), error.inputs());
        assertEquals(0, error.position());
    }

    @Test
    void aLaterQuestionThatNobodyAnswersGivesTheWholeMissingList() {
        CommandSpec spec =
                CommandSpec.of("close").input(asking("id"), asking("reason"), asking("note"));
        List<Argument<?>> asked = new ArrayList<>();
        Answers answers = argument -> {
            asked.add(argument);
            return argument.name().equals("id") ? SECRET : null;
        };

        DiwanConsoleWrongInputException error = failAsking(spec, answers);

        assertEquals(WrongInputReason.MISSING, error.reason());
        assertEquals(List.of("id", "reason", "note"), error.inputs());
        assertEquals(2, asked.size());
        assertHoldsNoSecret(error);
    }

    @Test
    void aFailureOfTheQuestionPassesUnchanged() {
        CommandSpec spec = CommandSpec.of("close").input(asking("id"));
        IllegalStateException thrown = new IllegalStateException("boom");
        Answers answers = argument -> {
            throw thrown;
        };

        assertSame(thrown, assertThrows(IllegalStateException.class,
                () -> TokenReader.read(spec, List.of(), answers)));
    }

    private static Argument<String> asking(String name) {
        return Argument.required(name, Values.text()).askWhenMissing("Which " + name + "?");
    }

    private static Answers recording(List<Argument<?>> asked, String answer) {
        return argument -> {
            asked.add(argument);
            return answer;
        };
    }

    private static DiwanConsoleWrongInputException failAsking(
            CommandSpec spec, Answers answers, String... words) {
        return assertThrows(DiwanConsoleWrongInputException.class,
                () -> TokenReader.read(spec, List.of(words), answers));
    }

    private static CommandSpec specWith(ValueType<String> type) {
        return CommandSpec.of("close").input(Argument.required("ticket", type));
    }

    private static void assertPlain(WrongInputReason reason, int position, String... words) {
        assertError(reason, List.of(), position, words);
    }

    private static DiwanConsoleWrongInputException assertWrong(
            WrongInputReason reason, String input, int position, String... words) {
        return assertError(reason, List.of(input), position, words);
    }

    private static DiwanConsoleWrongInputException assertError(
            WrongInputReason reason, List<String> inputs, int position, String... words) {
        List<String> tokens = new ArrayList<>();
        for (String word : words) {
            tokens.add(new String(word.toCharArray()));
        }
        DiwanConsoleWrongInputException error = fail(SPEC, tokens);

        assertEquals(reason, error.reason());
        assertEquals(inputs, error.inputs());
        assertEquals(position, error.position());
        assertEquals("prune", error.command());
        return error;
    }

    private static void assertNoLeak(
            WrongInputReason reason, List<String> inputs, int position, String... words) {
        assertHoldsNoSecret(assertError(reason, inputs, position, words));
    }

    private static DiwanConsoleWrongInputException fail(CommandSpec spec, List<String> tokens) {
        return assertThrows(
                DiwanConsoleWrongInputException.class, () -> TokenReader.read(spec, tokens));
    }

    private static void assertHoldsNoSecret(DiwanConsoleWrongInputException error) {
        assertTrue(error.getMessage().startsWith(PREFIX));
        assertNull(error.getCause());
        assertEquals(0, error.getSuppressed().length);
        LeakChecks.assertHoldsNowhere(error, SECRET);
    }
}
