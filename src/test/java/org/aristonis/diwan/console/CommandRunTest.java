// --- about start ---
// desc: Tests what a command body sees of its run: values, words, writers, level, calls and
//   the way to stop, status lines, questions and the stop of the run.
// outline: CommandRunTest, runOf, emptyRun, stoppable, contextOf, nesting,
//   writingBoth, meet
// --- about end ---
package org.aristonis.diwan.console;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.PrintWriter;
import java.io.StringWriter;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.BrokenBarrierException;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import org.aristonis.diwan.console.exception.BadDefinitionReason;
import org.aristonis.diwan.console.exception.DiwanConsoleBadDefinitionException;
import org.aristonis.diwan.console.exception.DiwanConsoleCommandFailedException;
import org.aristonis.diwan.console.input.Argument;
import org.aristonis.diwan.console.input.Input;
import org.aristonis.diwan.console.input.Values;
import org.aristonis.diwan.console.internal.run.CommandAccess;
import org.aristonis.diwan.console.internal.run.CommandRunner;
import org.aristonis.diwan.console.internal.run.RunContext;
import org.aristonis.diwan.console.internal.run.RunFrame;
import org.aristonis.diwan.console.internal.run.TestRuns;
import org.aristonis.diwan.console.internal.stop.RunStop;
import org.aristonis.diwan.console.internal.token.InputValues;
import org.aristonis.diwan.console.internal.token.RunFlags;
import org.aristonis.diwan.console.terminal.ScriptedTerminal;
import org.aristonis.diwan.console.terminal.Terminal;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class CommandRunTest {

    private static final int TIMEOUT_SECONDS = 10;

    private final StringWriter outputText = new StringWriter();
    private final StringWriter errorText = new StringWriter();
    private final PrintWriter output = new PrintWriter(outputText);
    private final PrintWriter errors = new PrintWriter(errorText);

    private static CommandRun runOf(List<String> tokens, Map<Input<?>, Object> values) {
        // Making a command installs the way to a new run.
        Command.of(CommandSpec.of("migrate"), run -> 0);
        return CommandAccess.newRun(
                "migrate", tokens, new InputValues(values), TestRuns.context());
    }

    private static CommandRun emptyRun() {
        return runOf(Collections.<String>emptyList(), new HashMap<Input<?>, Object>());
    }

    @Test
    void getGivesTheValueOfTheInput() {
        Argument<Integer> days = Argument.required("days", Values.integer());
        Map<Input<?>, Object> values = new HashMap<>();
        values.put(days, 7);

        int value = runOf(Collections.<String>emptyList(), values).get(days);

        assertEquals(7, value);
    }

    @Test
    void getWithAnOlderCopyOfAnInputWorks() {
        Argument<Integer> days = Argument.required("days", Values.integer());
        Map<Input<?>, Object> values = new HashMap<>();
        values.put(days.description("How many days"), 7);

        int value = runOf(Collections.<String>emptyList(), values).get(days);

        assertEquals(7, value);
    }

    @Test
    void getWithAnInputTheCommandDoesNotHoldIsRefused() {
        Argument<Integer> held = Argument.required("days", Values.integer());
        Argument<Integer> other = Argument.required("days", Values.integer());
        Map<Input<?>, Object> values = new HashMap<>();
        values.put(held, 7);
        CommandRun run = runOf(Collections.<String>emptyList(), values);

        DiwanConsoleBadDefinitionException error =
                assertThrows(DiwanConsoleBadDefinitionException.class, () -> run.get(other));

        assertEquals(BadDefinitionReason.UNKNOWN_INPUT, error.reason());
        assertEquals("days", error.name());
    }

    @Test
    void tokensGivesTheListTheRunWasMadeWith() {
        List<String> tokens = Collections.unmodifiableList(Arrays.asList("\"x\"", "*.txt"));

        CommandRun run = runOf(tokens, new HashMap<Input<?>, Object>());

        assertSame(tokens, run.tokens());
    }

    @Test
    void failWithoutThrowStopsTheBody() {
        AtomicBoolean wentOn = new AtomicBoolean();
        CommandBody body = run -> {
            run.fail("x");
            wentOn.set(true);
            return 0;
        };
        CommandRun run = emptyRun();

        DiwanConsoleCommandFailedException error =
                assertThrows(DiwanConsoleCommandFailedException.class, () -> body.run(run));

        assertEquals("migrate", error.command());
        assertFalse(wentOn.get());
    }

    @Test
    void failKeepsTheTextAsGiven() {
        CommandRun run = emptyRun();

        DiwanConsoleCommandFailedException error = assertThrows(
                DiwanConsoleCommandFailedException.class, () -> run.fail("100% %s"));

        assertEquals("migrate", error.command());
        // The base class puts the code in front of the message, so only the end is compared.
        assertTrue(error.getMessage().endsWith("100% %s"), error.getMessage());
    }

    @Test
    void toStringGivesNoTypedWordAndNoValue() {
        Argument<String> key = Argument.value("key", Values.text(), "zqxsecret");
        Map<Input<?>, Object> values = new HashMap<>();
        values.put(key, "zqxsecret");
        CommandRun run = runOf(Collections.singletonList("zqxsecret"), values);

        String text = run.toString();

        assertEquals("zqxsecret", run.get(key));
        assertEquals("command run migrate", text);
        assertFalse(text.contains("zqxsecret"));
    }

    @Test
    void resultsAndWarningsGoToTheirOwnWriter() throws Exception {
        CommandRunner.run(writingBoth(), Collections.<String>emptyList(),
                contextOf(Verbosity.NORMAL, nesting()));

        assertEquals("result\n", outputText.toString());
        assertEquals("warning\n", errorText.toString());
    }

    @Test
    void oneWriterForBothKeepsTheOrder() throws Exception {
        RunContext context = new RunContext(
                RunFrame.plain(output, output, Verbosity.NORMAL, TestRuns.stop()), nesting());

        CommandRunner.run(writingBoth(), Collections.<String>emptyList(), context);

        assertEquals("result\nwarning\n", outputText.toString());
    }

    @Test
    void aQuietRunDropsTheResultAndKeepsTheWarning() throws Exception {
        CommandRunner.run(writingBoth(), Collections.<String>emptyList(),
                contextOf(Verbosity.QUIET, nesting()));

        assertEquals("", outputText.toString());
        assertEquals("warning\n", errorText.toString());
    }

    @ParameterizedTest
    @CsvSource({
        "QUIET, QUIET, true",
        "QUIET, NORMAL, false",
        "NORMAL, QUIET, true",
        "NORMAL, NORMAL, true",
        "NORMAL, VERBOSE, false",
        "VERY_VERBOSE, VERBOSE, true",
        "VERY_VERBOSE, VERY_VERBOSE, true",
        "VERY_VERBOSE, DEBUG, false",
        "DEBUG, DEBUG, true"
    })
    void aLevelIsShownWhenTheRunIsAtLeastThatLevel(
            Verbosity runLevel, Verbosity asked, boolean expected) throws Exception {
        AtomicBoolean shown = new AtomicBoolean(!expected);
        Command command = Command.of(CommandSpec.of("report"), run -> {
            shown.set(run.shows(asked));
            return 0;
        });

        CommandRunner.run(command, Collections.<String>emptyList(),
                contextOf(runLevel, nesting()));

        assertEquals(expected, shown.get());
    }

    @Test
    void showsRefusesNull() {
        CommandRun run = emptyRun();

        assertThrows(NullPointerException.class, () -> run.shows(null));
    }

    @Test
    void theLevelWordsStayAmongTheTokens() throws Exception {
        List<String> seen = new ArrayList<>();
        Command command = Command.of(CommandSpec.of("report"), run -> {
            seen.addAll(run.tokens());
            return 0;
        });

        CommandRunner.run(command, Arrays.asList("-q", "-vvv"),
                contextOf(Verbosity.QUIET, nesting()));

        assertEquals(Arrays.asList("-q", "-vvv"), seen);
    }

    @Test
    void aClosedQuietWriterDoesNotReachTheNextRun() throws Exception {
        List<PrintWriter> given = new ArrayList<>();
        Command command = Command.of(CommandSpec.of("report"), run -> {
            given.add(run.output());
            run.output().println("dropped");
            run.output().close();
            return 0;
        });

        CommandRunner.run(command, Collections.<String>emptyList(),
                contextOf(Verbosity.QUIET, nesting()));
        RunContext second = contextOf(Verbosity.QUIET, nesting());

        assertNotSame(given.get(0), second.output());
        second.output().println("dropped");
        assertFalse(second.output().checkError());
        output.print("still open");
        assertFalse(output.checkError());
        assertEquals("still open", outputText.toString());
    }

    @Test
    void runsOnTwoThreadsKeepTheirOwnLevel() throws Exception {
        CyclicBarrier barrier = new CyclicBarrier(2);
        Command command = Command.of(CommandSpec.of("report"), run -> {
            meet(barrier);
            run.output().print(run.shows(Verbosity.VERBOSE) ? "more" : "less");
            run.errors().print("warning");
            return 0;
        });
        StringWriter quietOutput = new StringWriter();
        StringWriter quietErrors = new StringWriter();
        RunContext quiet = new RunContext(
                RunFrame.plain(new PrintWriter(quietOutput), new PrintWriter(quietErrors),
                        Verbosity.QUIET, TestRuns.stop()),
                nesting());
        RunContext verbose = contextOf(Verbosity.VERBOSE, nesting());
        ExecutorService executor = Executors.newFixedThreadPool(2);

        try {
            Future<Integer> first = executor.submit(() ->
                    CommandRunner.run(command, Collections.<String>emptyList(), quiet));
            Future<Integer> second = executor.submit(() ->
                    CommandRunner.run(command, Collections.<String>emptyList(), verbose));
            first.get(TIMEOUT_SECONDS, TimeUnit.SECONDS);
            second.get(TIMEOUT_SECONDS, TimeUnit.SECONDS);
        } finally {
            executor.shutdownNow();
        }

        assertEquals("", quietOutput.toString());
        assertEquals("warning", quietErrors.toString());
        assertEquals("more", outputText.toString());
        assertEquals("warning", errorText.toString());
    }

    @Test
    void aCallWritesToTheSameWritersAndReturnsTheStatus() throws Exception {
        AtomicInteger status = new AtomicInteger();
        Command outer = Command.of(CommandSpec.of("deploy"), run -> {
            run.output().print("before\n");
            status.set(run.call("cache:clear"));
            run.output().print("after\n");
            return 0;
        });
        Command inner = Command.of(CommandSpec.of("cache:clear"), run -> {
            run.output().print("cleared\n");
            run.errors().print("slow\n");
            return 3;
        });

        CommandRunner.run(outer, Collections.<String>emptyList(),
                contextOf(Verbosity.NORMAL, nesting(inner)));

        assertEquals(3, status.get());
        assertEquals("before\ncleared\nafter\n", outputText.toString());
        assertEquals("slow\n", errorText.toString());
    }

    @Test
    void aSilentCallRunsTheCommandAndWritesNothing() throws Exception {
        AtomicInteger runs = new AtomicInteger();
        AtomicInteger status = new AtomicInteger();
        Command outer = Command.of(CommandSpec.of("deploy"), run -> {
            run.output().print("before\n");
            status.set(run.callSilently("cache:clear"));
            run.output().print("after\n");
            return 0;
        });
        Command inner = Command.of(CommandSpec.of("cache:clear"), run -> {
            runs.incrementAndGet();
            run.output().print("cleared\n");
            run.errors().print("slow\n");
            return 3;
        });

        CommandRunner.run(outer, Collections.<String>emptyList(),
                contextOf(Verbosity.NORMAL, nesting(inner)));

        assertEquals(1, runs.get());
        assertEquals(3, status.get());
        assertEquals("before\nafter\n", outputText.toString());
        assertEquals("", errorText.toString());
    }

    @Test
    void aQuietRunHandsItsRealWriterToTheCalledCommand() throws Exception {
        List<Object> received = new ArrayList<>();
        RunContext.Caller recording = (command, arguments, frame) -> {
            received.addAll(Arrays.asList(frame.output(), frame.errors(), frame.level()));
            return 0;
        };
        Command outer = Command.of(CommandSpec.of("deploy"), run -> run.call("cache:clear"));

        CommandRunner.run(outer, Collections.<String>emptyList(),
                contextOf(Verbosity.QUIET, recording));

        assertSame(output, received.get(0));
        assertSame(errors, received.get(1));
        assertEquals(Verbosity.QUIET, received.get(2));
    }

    @Test
    void aLevelWordOfACalledCommandLeavesTheCallingRunAsItWas() throws Exception {
        Command outer = Command.of(CommandSpec.of("deploy"), run -> {
            run.call("cache:clear", "-q");
            run.call("cache:clear", "-vvv");
            run.output().print(run.shows(Verbosity.VERBOSE) ? "more" : "outer\n");
            return 0;
        });

        CommandRunner.run(outer, Collections.<String>emptyList(),
                contextOf(Verbosity.NORMAL, nesting(writingBoth())));

        assertEquals("result\nouter\n", outputText.toString());
        assertEquals("warning\nwarning\n", errorText.toString());
    }

    @Test
    void aVerboseWordDoesNotEndAQuietOuterRun() throws Exception {
        Command outer = Command.of(
                CommandSpec.of("deploy"), run -> run.call("cache:clear", "-vvv"));

        CommandRunner.run(outer, Collections.<String>emptyList(),
                contextOf(Verbosity.QUIET, nesting(writingBoth())));

        assertEquals("", outputText.toString());
        assertEquals("warning\n", errorText.toString());
    }

    @Test
    void theWordsOfACallAreCopiedAndReadOnly() {
        List<List<String>> received = new ArrayList<>();
        RunContext.Caller recording = (command, arguments, frame) -> {
            received.add(arguments);
            return 0;
        };
        CommandRun run = CommandAccess.newRun("migrate", Collections.<String>emptyList(),
                new InputValues(new HashMap<Input<?>, Object>()),
                contextOf(Verbosity.NORMAL, recording));
        String[] words = {"a", "b"};

        run.call("cache:clear", words);
        run.callSilently("cache:clear", words);
        words[0] = "z";

        for (List<String> list : received) {
            assertEquals(Arrays.asList("a", "b"), list);
            assertThrows(UnsupportedOperationException.class, () -> list.set(0, "z"));
        }
        assertEquals(2, received.size());
    }

    @Test
    void aNullCommandArrayOrWordIsRefusedBeforeTheCall() {
        AtomicInteger calls = new AtomicInteger();
        RunContext.Caller counting =
                (command, arguments, frame) -> calls.incrementAndGet();
        CommandRun run = CommandAccess.newRun("migrate", Collections.<String>emptyList(),
                new InputValues(new HashMap<Input<?>, Object>()),
                contextOf(Verbosity.NORMAL, counting));
        Class<NullPointerException> refused = NullPointerException.class;

        assertThrows(refused, () -> run.call(null));
        assertThrows(refused, () -> run.call("x", (String[]) null));
        assertThrows(refused, () -> run.call("x", "a", null));
        assertThrows(refused, () -> run.callSilently(null));
        assertThrows(refused, () -> run.callSilently("x", (String[]) null));
        assertThrows(refused, () -> run.callSilently("x", "a", null));
        assertEquals(0, calls.get());
        run.call("x", "a");
        assertEquals(1, calls.get());
    }

    @Test
    void whatTheCalledCommandThrowsPassesUnchanged() {
        AssertionError error = new AssertionError("inner");
        IllegalStateException exception = new IllegalStateException("inner");
        RunContext.Caller failing = (command, arguments, frame) -> {
            if (command.equals("error")) {
                throw error;
            }
            throw exception;
        };
        CommandRun run = CommandAccess.newRun("migrate", Collections.<String>emptyList(),
                new InputValues(new HashMap<Input<?>, Object>()),
                contextOf(Verbosity.NORMAL, failing));

        assertSame(error, assertThrows(AssertionError.class, () -> run.call("error")));
        assertSame(error, assertThrows(AssertionError.class, () -> run.callSilently("error")));
        assertSame(exception,
                assertThrows(IllegalStateException.class, () -> run.call("exception")));
        assertSame(exception,
                assertThrows(IllegalStateException.class, () -> run.callSilently("exception")));
    }

    @Test
    void statusLinesAndTablesGoToTheWritersOfTheRun() throws Exception {
        Command command = Command.of(CommandSpec.of("report"), run -> {
            run.styled().info("done");
            run.styled().error("broken");
            return 0;
        });

        CommandRunner.run(command, Collections.<String>emptyList(),
                contextOf(Verbosity.NORMAL, nesting()));

        assertEquals("done" + System.lineSeparator(), outputText.toString());
        assertEquals("broken" + System.lineSeparator(), errorText.toString());
    }

    @Test
    void statusLinesTakeTheColourOfTheirOwnWriter() throws Exception {
        Command command = Command.of(CommandSpec.of("report"), run -> {
            run.styled().info("done");
            run.styled().warn("careful");
            return 0;
        });
        RunContext context = new RunContext(
                RunFrame.atTerminal(Terminal.scripted(), output, errors, true, false,
                        () -> 3, TestRuns.stop()),
                nesting());

        CommandRunner.run(command, Collections.<String>emptyList(), context);

        assertEquals("\u001B[32mdone\u001B[0m" + System.lineSeparator(), outputText.toString());
        assertEquals("careful" + System.lineSeparator(), errorText.toString());
    }

    @Test
    void aQuietRunDropsInfoAndTablesAndKeepsWarnings() throws Exception {
        Command command = Command.of(CommandSpec.of("report"), run -> {
            run.styled().info("done");
            run.styled().table(Arrays.asList("id"), Arrays.asList(Arrays.asList(1)));
            run.styled().warn("careful");
            return 0;
        });

        CommandRunner.run(command, Collections.<String>emptyList(),
                contextOf(Verbosity.QUIET, nesting()));

        assertEquals("", outputText.toString());
        assertEquals("careful" + System.lineSeparator(), errorText.toString());
    }

    @Test
    void askingAsksAtTheTerminalOfTheRun() throws Exception {
        ScriptedTerminal terminal = Terminal.scripted("ann");
        AtomicReference<String> answer = new AtomicReference<>();
        Command command = Command.of(CommandSpec.of("greet"), run -> {
            answer.set(run.ask().text("Name?"));
            return 0;
        });
        RunContext context = new RunContext(
                RunFrame.atTerminal(terminal, output, errors, false, false,
                        () -> 3, TestRuns.stop()),
                nesting());

        CommandRunner.run(command, Collections.<String>emptyList(), context);

        assertEquals("ann", answer.get());
        assertEquals(Collections.singletonList("Name? "), terminal.questions());
    }

    @Test
    void aMissingArgumentWithAQuestionIsAskedBeforeTheBody() throws Exception {
        Argument<String> user =
                Argument.required("user", Values.text()).askWhenMissing("Which user?");
        ScriptedTerminal terminal = Terminal.scripted("ann");
        AtomicReference<String> seen = new AtomicReference<>();
        Command command = Command.of(CommandSpec.of("greet").input(user), run -> {
            seen.set(run.get(user));
            return 0;
        });
        RunContext context = new RunContext(
                RunFrame.atTerminal(terminal, output, errors, false, false,
                        () -> 3, TestRuns.stop()),
                nesting());

        CommandRunner.run(command, Collections.<String>emptyList(), context);

        assertEquals("ann", seen.get());
        assertEquals(Collections.singletonList("Which user? "), terminal.questions());
    }

    @Test
    void stylingAndAskingDoNotMakeTheRunTakePartInTheStop() {
        RunStop stop = TestRuns.stop();
        CommandRun run = stoppable(stop);

        run.styled();
        run.ask();

        assertFalse(stop.isTakingPart());
    }

    @Test
    void eachStopMethodMakesTheRunTakePart() throws Exception {
        RunStop asked = TestRuns.stop();
        RunStop waited = TestRuns.stop();
        RunStop registered = TestRuns.stop();

        stoppable(asked).isStopRequested();
        stoppable(waited).awaitStop(Duration.ZERO);
        stoppable(registered).onStop(() -> { });

        assertTrue(asked.isTakingPart());
        assertTrue(waited.isTakingPart());
        assertTrue(registered.isTakingPart());
    }

    @Test
    void theStopMethodsSeeARequestedStop() throws Exception {
        RunStop stop = TestRuns.stop();
        CommandRun run = stoppable(stop);
        assertFalse(run.isStopRequested());
        assertFalse(run.awaitStop(Duration.ZERO));

        stop.request();

        assertTrue(run.isStopRequested());
        assertTrue(run.awaitStop(Duration.ofSeconds(TIMEOUT_SECONDS)));
    }

    @Test
    void cleanupsRunNewestFirstAndOneRegisteredAfterTheStopRunsAtOnce() {
        RunStop stop = TestRuns.stop();
        CommandRun run = stoppable(stop);
        List<String> ran = new ArrayList<>();
        run.onStop(() -> ran.add("first"));
        run.onStop(() -> ran.add("second"));

        stop.request();
        run.onStop(() -> ran.add("late"));

        assertEquals(Arrays.asList("second", "first", "late"), ran);
    }

    @Test
    void theStopMethodsRefuseNull() {
        CommandRun run = stoppable(TestRuns.stop());

        assertThrows(NullPointerException.class, () -> run.awaitStop(null));
        assertThrows(NullPointerException.class, () -> run.onStop(null));
    }

    @Test
    void aStopDuringACalledCommandReachesBothCleanupsOnce() throws Exception {
        List<String> ran = new ArrayList<>();
        AtomicBoolean seen = new AtomicBoolean();
        RunStop stop = TestRuns.stop();
        Command inner = Command.of(CommandSpec.of("cache:clear"), run -> {
            run.onStop(() -> ran.add("inner"));
            stop.request();
            seen.set(run.isStopRequested());
            return 0;
        });
        Command outer = Command.of(CommandSpec.of("deploy"), run -> {
            run.onStop(() -> ran.add("outer"));
            return run.call("cache:clear");
        });
        RunContext context = new RunContext(
                RunFrame.plain(output, errors, Verbosity.NORMAL, stop), nesting(inner));

        CommandRunner.run(outer, Collections.<String>emptyList(), context);

        assertTrue(seen.get());
        assertEquals(Arrays.asList("inner", "outer"), ran);
    }

    private CommandRun stoppable(RunStop stop) {
        // Making a command installs the way to a new run.
        Command.of(CommandSpec.of("migrate"), run -> 0);
        return CommandAccess.newRun("migrate", Collections.<String>emptyList(),
                new InputValues(new HashMap<Input<?>, Object>()),
                new RunContext(
                        RunFrame.plain(output, errors, Verbosity.NORMAL, stop), nesting()));
    }

    private RunContext contextOf(Verbosity level, RunContext.Caller caller) {
        return new RunContext(
                RunFrame.plain(output, errors, level, TestRuns.stop()), caller);
    }

    /** A caller that runs the given commands by name, with the level rule of a real run. */
    private static RunContext.Caller nesting(Command... commands) {
        return new RunContext.Caller() {
            @Override
            public int call(String name, List<String> arguments, RunFrame outer) {
                RunFrame frame = outer.at(RunFlags.of(arguments).level(outer.level()));
                for (Command command : commands) {
                    if (command.spec().name().equals(name)) {
                        RunContext context = new RunContext(frame, this);
                        try {
                            return CommandRunner.run(command, arguments, context);
                        } catch (Exception failure) {
                            throw new AssertionError(failure);
                        } finally {
                            context.close();
                        }
                    }
                }
                throw new AssertionError("no command " + name);
            }
        };
    }

    private static Command writingBoth() {
        return Command.of(CommandSpec.of("cache:clear"), run -> {
            run.output().print("result\n");
            run.errors().print("warning\n");
            return 0;
        });
    }

    private static void meet(CyclicBarrier barrier)
            throws InterruptedException, BrokenBarrierException, TimeoutException {
        barrier.await(TIMEOUT_SECONDS, TimeUnit.SECONDS);
    }
}
