// --- about start ---
// desc: Tests the command dispatcher with a terminal and a stop: what nested commands share,
//   what is refused before the start steps and what a run leaves behind.
// outline: CommandDispatcherTerminalTest, CountingTerminal, FakeScreens, dispatcher, command
// --- about end ---
package org.aristonis.diwan.console.internal.kernel;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.PrintWriter;
import java.io.StringWriter;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;
import org.aristonis.diwan.console.Command;
import org.aristonis.diwan.console.CommandBody;
import org.aristonis.diwan.console.CommandRun;
import org.aristonis.diwan.console.CommandSpec;
import org.aristonis.diwan.console.EndStep;
import org.aristonis.diwan.console.StartStep;
import org.aristonis.diwan.console.input.Argument;
import org.aristonis.diwan.console.input.Values;
import org.aristonis.diwan.console.internal.config.MapConfigSource;
import org.aristonis.diwan.console.internal.config.Settings;
import org.aristonis.diwan.console.internal.stop.RunStop;
import org.aristonis.diwan.console.terminal.Reply;
import org.aristonis.diwan.console.terminal.ScriptedTerminal;
import org.aristonis.diwan.console.terminal.Terminal;
import org.aristonis.diwan.contracts.config.ConfigValues;
import org.junit.jupiter.api.Test;

class CommandDispatcherTerminalTest {

    private static final String EOL = System.lineSeparator();
    private static final String ESCAPE = "\u001B[";

    private final StringWriter output = new StringWriter();
    private final StringWriter errors = new StringWriter();
    private final PrintWriter out = new PrintWriter(output);
    private final PrintWriter err = new PrintWriter(errors);
    private final AtomicInteger starts = new AtomicInteger();
    private final List<Integer> ended = new ArrayList<>();
    private final List<Throwable> received = new ArrayList<>();
    // Set by the tests whose commands reach back into their own dispatcher.
    private CommandDispatcher self;

    @Test
    void theWritersOfTheTerminalAreTheWritersOfTheRun() {
        ScriptedTerminal terminal = Terminal.scripted();
        CommandDispatcher dispatcher = dispatcher(command("x", run -> {
            run.output().println("result");
            run.errors().println("warning");
            return 3;
        }));

        assertEquals(3, handle(dispatcher, terminal, "x"));

        assertEquals("result" + EOL, terminal.outputText());
        assertEquals("warning" + EOL, terminal.errorText());
    }

    @Test
    void aMissingTerminalWriterOrWordIsRefusedBeforeTheStartSteps() {
        CommandDispatcher dispatcher = dispatcher(command("x", run -> 0));
        CountingTerminal noOutput = new CountingTerminal(Terminal.scripted());
        noOutput.output = null;
        CountingTerminal noErrors = new CountingTerminal(Terminal.scripted());
        noErrors.errors = null;

        assertThrows(NullPointerException.class,
                () -> dispatcher.handle(Collections.singletonList("x"), (Terminal) null));
        assertThrows(NullPointerException.class, () -> handle(dispatcher, noOutput, "x"));
        assertThrows(NullPointerException.class, () -> handle(dispatcher, noErrors, "x"));
        assertThrows(NullPointerException.class,
                () -> handle(dispatcher, Terminal.scripted(), "x", null));
        dispatcher.terminate(null, 1);

        assertEquals(0, starts.get());
        assertTrue(ended.isEmpty());
        assertEquals(0, handle(dispatcher, Terminal.scripted(), "x"));
        assertEquals(1, starts.get());
    }

    @Test
    void aTerminalThatThrowsPassesOutBeforeTheStartSteps() {
        IllegalStateException broken = new IllegalStateException("colour");
        CountingTerminal terminal = new CountingTerminal(Terminal.scripted());
        terminal.onColor = broken;
        CommandDispatcher dispatcher = dispatcher(command("x", run -> 0));

        assertSame(broken, assertThrows(IllegalStateException.class,
                () -> handle(dispatcher, terminal, "x")));

        assertEquals(0, starts.get());
        assertEquals(0, handle(dispatcher, Terminal.scripted(), "x"));
        assertEquals(1, starts.get());
    }

    @Test
    void theTerminalIsAskedForItsWritersAndColourOnceForARunAndItsNestedRuns() {
        CountingTerminal terminal = new CountingTerminal(Terminal.scripted());
        CommandDispatcher dispatcher = dispatcher(
                command("outer", run -> run.call("inner")),
                command("inner", run -> {
                    run.styled().info("done");
                    return 0;
                }));

        assertEquals(0, handle(dispatcher, terminal, "outer"));

        assertEquals(Arrays.asList(1, 1, 1, 1), Arrays.asList(terminal.outputAsked,
                terminal.errorsAsked, terminal.colorOutputAsked, terminal.colorErrorsAsked));
    }

    @Test
    void theRunStopIsReleasedAfterSuccessFailureAndError() {
        List<CommandRun> runs = new ArrayList<>();
        AssertionError error = new AssertionError("command");
        CommandDispatcher dispatcher = dispatcher(
                command("ok", keeping(runs, 0)),
                command("fails", run -> {
                    runs.add(run);
                    throw new IllegalStateException("failure");
                }),
                command("dies", run -> {
                    runs.add(run);
                    throw error;
                }));

        handle(dispatcher, Terminal.scripted(), "ok");
        handle(dispatcher, Terminal.scripted(), "fails");
        assertThrows(AssertionError.class,
                () -> handle(dispatcher, Terminal.scripted(), "dies"));
        dispatcher.handle(Collections.singletonList("ok"), out, err);
        assertThrows(AssertionError.class,
                () -> dispatcher.handle(Collections.singletonList("dies"), out, err));
        dispatcher.call("ok", Collections.emptyList(), out, err);
        assertThrows(AssertionError.class,
                () -> dispatcher.call("dies", Collections.emptyList(), out, err));
        dispatcher.requestStop();

        assertEquals(7, runs.size());
        runs.forEach(run -> assertFalse(run.isStopRequested()));
    }

    @Test
    void theGivenStopIsNotReleasedByAStoppableRun() {
        CommandDispatcher dispatcher = dispatcher(command("x", run -> 0));
        RunStop stop = dispatcher.newRunStop();

        assertEquals(0, dispatcher.handleStoppable(
                Collections.singletonList("x"), Terminal.scripted(), stop));
        dispatcher.requestStop();

        assertTrue(stop.isRequested());
        dispatcher.release(stop);
    }

    @Test
    void aReleasedStopIsNotReachedByALaterRequest() {
        CommandDispatcher dispatcher = dispatcher(command("x", run -> 0));
        RunStop stop = dispatcher.newRunStop();

        dispatcher.release(stop);
        dispatcher.requestStop();

        assertFalse(stop.isRequested());
        assertTrue(dispatcher.stop().isRequested());
    }

    @Test
    void theCleanupsOfALevelThatReturnedDoNotRun() {
        List<String> ran = new ArrayList<>();
        CommandDispatcher dispatcher = dispatcher(
                command("outer", run -> {
                    run.onStop(() -> ran.add("outer"));
                    run.call("inner");
                    self.requestStop();
                    return 0;
                }),
                command("inner", run -> {
                    run.onStop(() -> ran.add("inner"));
                    return 0;
                }));
        self = dispatcher;

        assertEquals(0, handle(dispatcher, Terminal.scripted(), "outer"));

        assertEquals(Collections.singletonList("outer"), ran);
    }

    @Test
    void anInnerCommandSharesTheStopAndTheCleanupOfBothRunsOnce() {
        List<String> ran = new ArrayList<>();
        List<Boolean> seen = new ArrayList<>();
        CommandDispatcher dispatcher = dispatcher(
                command("outer", run -> {
                    run.onStop(() -> ran.add("outer"));
                    run.call("inner");
                    seen.add(run.isStopRequested());
                    return 0;
                }),
                command("inner", run -> {
                    run.onStop(() -> ran.add("inner"));
                    self.requestStop();
                    seen.add(run.isStopRequested());
                    return 0;
                }));
        self = dispatcher;

        assertEquals(0, handle(dispatcher, Terminal.scripted(), "outer"));

        assertEquals(Arrays.asList(true, true), seen);
        assertEquals(Arrays.asList("inner", "outer"), ran);
    }

    @Test
    void anExceptionOfACleanupGoesToTheReceiver() {
        IllegalStateException broken = new IllegalStateException("cleanup");
        CommandDispatcher dispatcher = dispatcher(command("x", run -> {
            run.onStop(() -> {
                throw broken;
            });
            self.requestStop();
            return 0;
        }));
        self = dispatcher;

        assertEquals(0, handle(dispatcher, Terminal.scripted(), "x"));

        assertEquals(Collections.singletonList(broken), received);
    }

    @Test
    void anErrorOfACleanupLeavesTheDepthRightAndTheNextRunCanBeEnded() {
        AssertionError cleanup = new AssertionError("cleanup");
        CommandDispatcher dispatcher = dispatcher(1,
                command("x", run -> {
                    run.onStop(() -> {
                        throw cleanup;
                    });
                    // Marked only, so the cleanup is left to the end of the level.
                    self.stop().mark();
                    return 0;
                }),
                command("ok", run -> 0));
        self = dispatcher;

        assertSame(cleanup, assertThrows(AssertionError.class,
                () -> handle(dispatcher, Terminal.scripted(), "x")));
        assertEquals(0, handle(dispatcher, Terminal.scripted(), "ok"));
        dispatcher.terminate(null, 0);

        assertEquals(Collections.singletonList(0), ended);
    }

    @Test
    void anErrorOfACleanupReplacesAnExceptionOfTheCommandButNotItsError() {
        AssertionError passing = new AssertionError("command");
        self = dispatcher(1, command("x", run -> {
            failingCleanup(run);
            throw passing;
        }));

        AssertionError thrown = assertThrows(AssertionError.class,
                () -> handle(self, Terminal.scripted(), "x"));
        assertSame(passing, thrown);
        assertEquals(0, thrown.getSuppressed().length);

        // A new dispatcher, because the stop of the first one stays requested.
        IllegalStateException failure = new IllegalStateException("failure");
        self = dispatcher(1, command("x", run -> {
            failingCleanup(run);
            throw failure;
        }));

        AssertionError cleanup = assertThrows(AssertionError.class,
                () -> handle(self, Terminal.scripted(), "x"));
        assertEquals("cleanup", cleanup.getMessage());
        assertEquals(Collections.singletonList(failure), received);
    }

    @Test
    void anInnerCommandTakesItsDefaultAfterTheOuterOneGotTheNoInteractionFlag() {
        List<Boolean> answers = new ArrayList<>();
        CommandDispatcher dispatcher = dispatcher(
                command("outer", run -> run.call("inner")),
                command("inner", run -> {
                    answers.add(run.ask().confirm("Sure?", false));
                    return 0;
                }));
        ScriptedTerminal silent = Terminal.scripted("y");
        ScriptedTerminal asked = Terminal.scripted("y");

        assertEquals(0, handle(dispatcher, silent, "outer", "-n"));
        assertEquals(0, handle(dispatcher, asked, "outer"));

        assertEquals(Arrays.asList(false, true), answers);
        assertTrue(silent.questions().isEmpty());
        assertEquals(1, asked.questions().size());
    }

    @Test
    void anInnerCommandKeepsColourAskingQuietAndTheEndOfTheInput() {
        List<Boolean> answers = new ArrayList<>();
        CommandDispatcher dispatcher = dispatcher(
                command("outer", run -> {
                    run.call("inner");
                    run.ask().confirm("Outer?", true);
                    return run.call("late");
                }),
                command("inner", run -> {
                    run.styled().info("hidden");
                    run.styled().warn("shown");
                    return 0;
                }),
                command("late", run -> {
                    answers.add(run.ask().confirm("Late?", false));
                    return 0;
                }),
                command("asks", run -> {
                    answers.add(run.ask().confirm("Sure?", false));
                    run.styled().info("told");
                    return 0;
                }),
                command("calls", run -> run.call("asks")));
        CountingTerminal loud = new CountingTerminal(Terminal.scripted("y"));
        loud.color = true;
        CountingTerminal ending = new CountingTerminal(Terminal.scripted());
        ending.color = true;

        assertEquals(0, handle(dispatcher, loud, "calls"));
        assertEquals(Collections.singletonList(true), answers);
        assertTrue(loud.script.outputText().startsWith(ESCAPE), loud.script.outputText());

        answers.clear();
        assertEquals(0, handle(dispatcher, ending, "outer"));
        assertEquals(1, ending.script.questions().size());
        assertEquals(Collections.singletonList(false), answers);

        CountingTerminal hushed = new CountingTerminal(Terminal.scripted());
        hushed.color = true;
        assertEquals(0, handle(dispatcher, hushed, "outer", "-q"));
        assertEquals("", hushed.script.outputText());
        assertTrue(hushed.script.errorText().startsWith(ESCAPE), hushed.script.errorText());
    }

    @Test
    void writersAndCallsFromCodeArePlainAndNeverAsk() {
        List<Boolean> answers = new ArrayList<>();
        CommandDispatcher dispatcher = dispatcher(command("x", run -> {
            answers.add(run.ask().confirm("Sure?", false));
            run.styled().info("told");
            return 0;
        }));

        dispatcher.handle(Collections.singletonList("x"), out, err);
        dispatcher.call("x", Collections.emptyList(), out, err);

        assertEquals(Arrays.asList(false, false), answers);
        assertEquals("told" + EOL + "told" + EOL, output.toString());
    }

    @Test
    void aSilentCallNeitherAsksNorWrites() {
        List<Boolean> answers = new ArrayList<>();
        CommandDispatcher dispatcher = dispatcher(
                command("outer", run -> run.callSilently("inner")),
                command("inner", run -> {
                    answers.add(run.ask().confirm("Sure?", false));
                    run.styled().error("lost");
                    run.styled().table(Collections.singletonList("a"),
                            Collections.singletonList(Collections.singletonList("b")));
                    return 0;
                }));
        ScriptedTerminal terminal = Terminal.scripted("y");

        assertEquals(0, handle(dispatcher, terminal, "outer"));

        assertEquals(Collections.singletonList(false), answers);
        assertTrue(terminal.questions().isEmpty());
        assertEquals("", terminal.outputText() + terminal.errorText());
    }

    @Test
    void theNumberOfTriesComesFromTheSettings() {
        CommandDispatcher dispatcher = dispatcher(Map.of("question_tries", 1),
                command("x", run -> {
                    run.ask().confirm("Sure?", false);
                    return 0;
                }));
        ScriptedTerminal terminal = Terminal.scripted("maybe", "y");

        assertEquals(1, handle(dispatcher, terminal, "x"));

        assertEquals(1, terminal.questions().size());
    }

    @Test
    void aHelpOrVersionScreenAsksNothingForAMissingArgument() {
        Argument<String> user =
                Argument.required("user", Values.text()).askWhenMissing("Which user?");
        CommandDispatcher dispatcher = dispatcher(
                Command.of(CommandSpec.of("x").input(user), run -> 0));
        ScriptedTerminal terminal = Terminal.scripted("amal");

        assertEquals(0, handle(dispatcher, terminal, "x", "--help"));
        assertEquals(0, handle(dispatcher, terminal, "x", "--version"));

        assertTrue(terminal.questions().isEmpty());
        assertEquals("help of x" + EOL + "version" + EOL, terminal.outputText());
    }

    private void failingCleanup(CommandRun run) {
        run.onStop(() -> {
            throw new AssertionError("cleanup");
        });
        self.stop().mark();
    }

    private static CommandBody keeping(List<CommandRun> runs, int status) {
        return run -> {
            runs.add(run);
            return status;
        };
    }

    private static int handle(CommandDispatcher dispatcher, Terminal terminal, String... words) {
        return dispatcher.handle(Arrays.asList(words), terminal);
    }

    private static Command command(String name, CommandBody body) {
        return Command.of(CommandSpec.of(name), body);
    }

    private CommandDispatcher dispatcher(Command... commands) {
        return dispatcher(Collections.<String, Object>emptyMap(), commands);
    }

    private CommandDispatcher dispatcher(int maxCallDepth, Command... commands) {
        return dispatcher(Map.of("max_call_depth", maxCallDepth), commands);
    }

    private CommandDispatcher dispatcher(Map<String, ?> config, Command... commands) {
        Settings settings = Settings.of(new MapConfigSource(
                ConfigValues.copyTree(Map.of("console", config)), ""));
        StartStep count = starts::incrementAndGet;
        EndStep record = (words, status) -> ended.add(status);
        CommandRegistry registry =
                CommandRegistry.of(Arrays.asList(commands), Collections.emptyMap());
        return new CommandDispatcher(registry, "x", new FakeScreens(),
                Arrays.asList(settings::load, count), Collections.singletonList(record),
                Collections.emptyList(), received::add, settings);
    }

    private static final class FakeScreens implements Screens {

        @Override
        public void help(Command command, PrintWriter output) {
            output.println("help of " + command.spec().name());
        }

        @Override
        public void version(PrintWriter output) {
            output.println("version");
        }
    }

    /** A scripted terminal that counts what is read from it and can be made faulty. */
    private static final class CountingTerminal implements Terminal {

        private final ScriptedTerminal script;
        private PrintWriter output;
        private PrintWriter errors;
        private RuntimeException onColor;
        private boolean color;
        private int outputAsked;
        private int errorsAsked;
        private int colorOutputAsked;
        private int colorErrorsAsked;

        private CountingTerminal(ScriptedTerminal script) {
            this.script = script;
            this.output = script.output();
            this.errors = script.errors();
        }

        @Override
        public PrintWriter output() {
            outputAsked++;
            return output;
        }

        @Override
        public PrintWriter errors() {
            errorsAsked++;
            return errors;
        }

        @Override
        public boolean isColorOutput() {
            colorOutputAsked++;
            if (onColor != null) {
                throw onColor;
            }
            return color;
        }

        @Override
        public boolean isColorErrors() {
            colorErrorsAsked++;
            return color;
        }

        @Override
        public boolean isInteractive() {
            return script.isInteractive();
        }

        @Override
        public Reply<String> readLine(String prompt) {
            return script.readLine(prompt);
        }

        @Override
        public Reply<char[]> readHidden(String prompt) {
            return script.readHidden(prompt);
        }
    }
}
