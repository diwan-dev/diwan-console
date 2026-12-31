// --- about start ---
// desc: Tests whole runs through CommandRunner: values read, refused words, exit status, failing
//   by hand, the copy of the words, the step around the body and what passes through unchanged.
// outline: CommandRunnerTest, Shade, needsId, assertWrongInput
// --- about end ---
package org.aristonis.diwan.console.internal.run;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicInteger;
import org.aristonis.diwan.console.Command;
import org.aristonis.diwan.console.CommandSpec;
import org.aristonis.diwan.console.DiwanConsoleErrorCode;
import org.aristonis.diwan.console.exception.DiwanConsoleCommandFailedException;
import org.aristonis.diwan.console.exception.DiwanConsoleWrongInputException;
import org.aristonis.diwan.console.exception.WrongInputReason;
import org.aristonis.diwan.console.input.Argument;
import org.aristonis.diwan.console.input.Option;
import org.aristonis.diwan.console.input.ValueType;
import org.aristonis.diwan.console.input.Values;
import org.aristonis.diwan.console.internal.ListChecks;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

class CommandRunnerTest {

    private enum Shade {
        DARK_BLUE,
        LIGHT_PINK
    }

    private final Argument<Integer> days = Argument.value("days", Values.integer(), 30);
    private final Option<Boolean> force = Option.flag("force").shortName('f');
    private final Option<List<String>> tags = Option.list("tag", Values.text());
    private final Option<Optional<String>> owner = Option.optional("owner", Values.text());
    private final Option<Shade> color = Option.value(
            "color", Values.choice(Shade.DARK_BLUE, Shade.LIGHT_PINK), Shade.LIGHT_PINK);
    private final CommandSpec report =
            CommandSpec.of("report").input(days, force, tags, owner, color);

    @Test
    void nothingTypedGivesTheDefaults() throws Exception {
        AtomicInteger calls = new AtomicInteger();
        Command command = Command.of(report, run -> {
            calls.incrementAndGet();
            assertEquals(Integer.valueOf(30), run.get(days));
            assertEquals(Boolean.FALSE, run.get(force));
            assertEquals(Arrays.asList(), run.get(tags));
            assertEquals(Optional.empty(), run.get(owner));
            assertEquals(Shade.LIGHT_PINK, run.get(color));
            assertEquals(Arrays.asList(), run.tokens());
            ListChecks.assertRefusesEveryChange(run.get(tags), "z");
            ListChecks.assertRefusesEveryChange(run.tokens(), "z");
            return 0;
        });

        assertEquals(0, TestRuns.run(command, new ArrayList<>()));
        assertEquals(1, calls.get());
    }

    @Test
    void typedValuesAreRead() throws Exception {
        AtomicInteger calls = new AtomicInteger();
        Command command = Command.of(report, run -> {
            calls.incrementAndGet();
            assertEquals(Integer.valueOf(0), run.get(days));
            assertEquals(Boolean.TRUE, run.get(force));
            assertEquals(Arrays.asList("a", "b"), run.get(tags));
            assertEquals(Optional.of("ann"), run.get(owner));
            assertEquals(Shade.DARK_BLUE, run.get(color));
            return 0;
        });

        TestRuns.run(command, Arrays.asList(
                "0", "-f", "--tag=a", "--tag", "b", "--owner", "ann", "--color=dark-blue"));

        assertEquals(1, calls.get());
    }

    @Test
    void optionsStandBeforeAndAfterArguments() throws Exception {
        AtomicInteger calls = new AtomicInteger();
        Command command = Command.of(report, run -> {
            calls.incrementAndGet();
            assertEquals(Integer.valueOf(7), run.get(days));
            assertEquals(Boolean.TRUE, run.get(force));
            assertEquals(Optional.of("ann"), run.get(owner));
            return 0;
        });

        TestRuns.run(command, Arrays.asList("--owner=ann", "7", "--force"));

        assertEquals(1, calls.get());
    }

    @Test
    void aBadValueStopsBeforeTheBody() {
        AtomicInteger calls = new AtomicInteger();

        DiwanConsoleWrongInputException error = assertThrows(
                DiwanConsoleWrongInputException.class,
                () -> TestRuns.run(needsId(calls), Arrays.asList("abc")));

        assertWrongInput(error, WrongInputReason.BAD_VALUE, Arrays.asList("id"), 1);
        assertEquals("java.lang.NumberFormatException", error.causeType());
        assertEquals(0, calls.get());
    }

    @Test
    void anUnknownOptionStopsBeforeTheBody() {
        AtomicInteger calls = new AtomicInteger();

        DiwanConsoleWrongInputException error = assertThrows(
                DiwanConsoleWrongInputException.class,
                () -> TestRuns.run(needsId(calls), Arrays.asList("7", "--nope")));

        assertWrongInput(error, WrongInputReason.UNKNOWN_OPTION, Arrays.asList(), 2);
        assertEquals(0, calls.get());
    }

    @Test
    void aMissingInputStopsBeforeTheBody() {
        AtomicInteger calls = new AtomicInteger();

        DiwanConsoleWrongInputException error = assertThrows(
                DiwanConsoleWrongInputException.class,
                () -> TestRuns.run(needsId(calls), new ArrayList<>()));

        assertWrongInput(error, WrongInputReason.MISSING, Arrays.asList("id"), 0);
        assertEquals(0, calls.get());
    }

    @ParameterizedTest
    @CsvSource({
        "0, 0",
        "1, 1",
        "3, 3",
        "255, 255",
        "256, 1",
        "-1, 1",
        "-2147483648, 1",
        "2147483647, 1"
    })
    void aStatusOutsideZeroTo255CountsAsOne(int returned, int expected) throws Exception {
        Command command = Command.of(CommandSpec.of("report"), run -> returned);

        assertEquals(expected, TestRuns.run(command, new ArrayList<>()));
    }

    @Test
    void failStopsTheBodyWithoutThrow() {
        AtomicInteger after = new AtomicInteger();
        Command command = Command.of(CommandSpec.of("report"), run -> {
            run.fail("100% %s");
            after.incrementAndGet();
            return 0;
        });

        DiwanConsoleCommandFailedException error = assertThrows(
                DiwanConsoleCommandFailedException.class,
                () -> TestRuns.run(command, new ArrayList<>()));

        assertEquals(DiwanConsoleErrorCode.COMMAND_FAILED, error.errorCode());
        assertEquals("report", error.command());
        assertEquals("diwan.console.COMMAND_FAILED: 100% %s", error.getMessage());
        assertEquals(0, after.get());
    }

    @Test
    void failStopsTheBodyWithThrow() {
        Command command = Command.of(CommandSpec.of("report"), run -> {
            throw run.fail("No users found");
        });

        DiwanConsoleCommandFailedException error = assertThrows(
                DiwanConsoleCommandFailedException.class,
                () -> TestRuns.run(command, new ArrayList<>()));

        assertEquals(DiwanConsoleErrorCode.COMMAND_FAILED, error.errorCode());
        assertEquals("diwan.console.COMMAND_FAILED: No users found", error.getMessage());
    }

    @Test
    void aChangeToTheCallersListIsNotSeen() throws Exception {
        List<String> typed = new ArrayList<>(Arrays.asList("7", "--tag=a"));
        Command command = Command.of(report, run -> {
            typed.set(0, "9");
            typed.clear();

            assertEquals(Arrays.asList("7", "--tag=a"), run.tokens());
            assertEquals(Integer.valueOf(7), run.get(days));
            assertEquals(Arrays.asList("a"), run.get(tags));
            ListChecks.assertRefusesEveryChange(run.tokens(), "z");
            ListChecks.assertRefusesEveryChange(run.get(tags), "z");
            return 3;
        });

        assertEquals(3, TestRuns.run(command, typed));
        assertTrue(typed.isEmpty());
    }

    @Test
    void aChangeToTheCallersListWhileAWordIsReadIsNotSeen() throws Exception {
        List<String> typed = new ArrayList<>(Arrays.asList("x", "--force"));
        ValueType<String> meddling = Values.of("meddling", text -> {
            typed.set(1, "--nope");
            return text;
        });
        CommandSpec spec =
                CommandSpec.of("report").input(Argument.required("id", meddling), force);
        Command command = Command.of(spec, run -> {
            assertEquals(Boolean.TRUE, run.get(force));
            return 0;
        });

        int status = TestRuns.run(command, typed);

        assertEquals(0, status);
        assertEquals(Arrays.asList("x", "--nope"), typed);
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "--days=+5", "--days=1e3", "--days=\u0665", "--days=2147483648", "--days="
    })
    void aWordThatIsNoWholeNumberStopsBeforeTheBody(String word) {
        AtomicInteger calls = new AtomicInteger();
        CommandSpec spec =
                CommandSpec.of("report").input(Option.value("days", Values.integer(), 30));
        Command command = Command.of(spec, run -> calls.incrementAndGet());

        DiwanConsoleWrongInputException error = assertThrows(
                DiwanConsoleWrongInputException.class,
                () -> TestRuns.run(command, Arrays.asList(word)));

        assertWrongInput(error, WrongInputReason.BAD_VALUE, Arrays.asList("days"), 1);
        assertEquals(0, calls.get());
    }

    @Test
    void anExceptionOfTheBodyPassesThrough() {
        IOException failure = new IOException("disk");
        Command command = Command.of(CommandSpec.of("report"), run -> {
            throw failure;
        });

        IOException thrown = assertThrows(
                IOException.class, () -> TestRuns.run(command, new ArrayList<>()));

        assertSame(failure, thrown);
    }

    @Test
    void anErrorOfTheBodyPassesThrough() {
        AssertionError failure = new AssertionError("body");
        Command command = Command.of(CommandSpec.of("report"), run -> {
            throw failure;
        });

        AssertionError thrown = assertThrows(
                AssertionError.class, () -> TestRuns.run(command, new ArrayList<>()));

        assertSame(failure, thrown);
    }

    @Test
    void anErrorOfAValueTypePassesThrough() {
        AssertionError failure = new AssertionError("type");
        ValueType<String> type = Values.of("broken", text -> {
            throw failure;
        });
        Command command = Command.of(
                CommandSpec.of("report").input(Argument.required("id", type)), run -> 0);

        AssertionError thrown = assertThrows(
                AssertionError.class, () -> TestRuns.run(command, Arrays.asList("x")));

        assertSame(failure, thrown);
    }

    @Test
    void anInterruptOfAValueTypeIsKept() {
        ValueType<String> type = Values.of("slow", text -> {
            throw new InterruptedException();
        });
        Command command = Command.of(
                CommandSpec.of("report").input(Argument.required("id", type)), run -> 0);

        try {
            DiwanConsoleWrongInputException error = assertThrows(
                    DiwanConsoleWrongInputException.class,
                    () -> TestRuns.run(command, Arrays.asList("x")));

            assertWrongInput(error, WrongInputReason.BAD_VALUE, Arrays.asList("id"), 1);
            assertEquals("java.lang.InterruptedException", error.causeType());
            assertTrue(Thread.interrupted());
            assertFalse(Thread.currentThread().isInterrupted());
        } finally {
            // Clears the flag when an assertion fails first, so no later test inherits it.
            Thread.interrupted();
        }
    }

    @Test
    void nullsAreRefusedBeforeAnythingRuns() {
        AtomicInteger calls = new AtomicInteger();
        ValueType<Integer> counting = Values.of("counting", text -> calls.incrementAndGet());
        Command command = Command.of(
                CommandSpec.of("report").input(Argument.required("id", counting)),
                run -> calls.incrementAndGet());

        assertThrows(
                NullPointerException.class, () -> TestRuns.run(null, new ArrayList<>()));
        assertThrows(NullPointerException.class, () -> TestRuns.run(command, null));
        assertThrows(
                NullPointerException.class,
                () -> TestRuns.run(command, Arrays.asList("x", null)));
        assertThrows(
                NullPointerException.class,
                () -> CommandRunner.run(command, Arrays.asList("1"), null));
        assertEquals(0, calls.get());
    }

    @Test
    void theStepAroundTheBodyIsCalledOnlyWhenTheWordsAreAccepted() throws Exception {
        AtomicInteger steps = new AtomicInteger();
        AtomicInteger calls = new AtomicInteger();
        Command command = needsId(calls);

        assertThrows(DiwanConsoleWrongInputException.class,
                () -> CommandRunner.run(command, Arrays.asList("x"), TestRuns.context(),
                        (run, body) -> steps.incrementAndGet()));
        assertEquals(0, steps.get());

        int status = CommandRunner.run(command, Arrays.asList("7"), TestRuns.context(),
                (run, body) -> {
                    steps.incrementAndGet();
                    assertEquals(Arrays.asList("7"), run.tokens());
                    body.run(run);
                    return 256;
                });

        assertEquals(1, status);
        assertEquals(1, steps.get());
        assertEquals(1, calls.get());
    }

    @ParameterizedTest
    @CsvSource({"0,0", "255,255", "256,1", "-1,1"})
    void aStatusOutsideTheRangeIsOne(int given, int expected) {
        assertEquals(expected, CommandRunner.statusOf(given));
    }

    private static Command needsId(AtomicInteger calls) {
        CommandSpec spec =
                CommandSpec.of("report").input(Argument.required("id", Values.integer()));
        return Command.of(spec, run -> calls.incrementAndGet());
    }

    private static void assertWrongInput(
            DiwanConsoleWrongInputException error,
            WrongInputReason reason,
            List<String> inputs,
            int position) {
        assertEquals(reason, error.reason());
        assertEquals(inputs, error.inputs());
        assertEquals(position, error.position());
    }
}
