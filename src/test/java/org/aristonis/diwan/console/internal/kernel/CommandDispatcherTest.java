// --- about start ---
// desc: Tests lookup, flags, screens, levels, nested calls, the depth limit and the end steps of
//   the command dispatcher.
// outline: CommandDispatcherTest, FakeScreens, command, dispatcher, handle, call
// --- about end ---
package org.aristonis.diwan.console.internal.kernel;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.PrintWriter;
import java.io.StringWriter;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import org.aristonis.diwan.console.Command;
import org.aristonis.diwan.console.CommandBody;
import org.aristonis.diwan.console.CommandSpec;
import org.aristonis.diwan.console.EndStep;
import org.aristonis.diwan.console.StartStep;
import org.aristonis.diwan.console.Verbosity;
import org.aristonis.diwan.console.exception.DiwanConsoleCallTooDeepException;
import org.aristonis.diwan.console.exception.DiwanConsoleUnknownCommandException;
import org.aristonis.diwan.console.exception.DiwanConsoleWrongInputException;
import org.aristonis.diwan.console.input.Argument;
import org.aristonis.diwan.console.input.Values;
import org.aristonis.diwan.console.internal.ListChecks;
import org.aristonis.diwan.console.internal.config.MapConfigSource;
import org.aristonis.diwan.console.internal.config.Settings;
import org.aristonis.diwan.contracts.config.ConfigValues;
import org.junit.jupiter.api.Test;

class CommandDispatcherTest {

    private static final int LIMIT = 16;
    private static final String EOL = System.lineSeparator();

    private final StringWriter output = new StringWriter();
    private final StringWriter errors = new StringWriter();
    private final PrintWriter out = new PrintWriter(output);
    private final PrintWriter err = new PrintWriter(errors);
    private final AtomicInteger runs = new AtomicInteger();
    private final List<String> ended = new ArrayList<>();
    private final EndStep recordEnd =
            (words, status) -> ended.add(words + " " + status);

    @Test
    void aCommandRunsByItsExactNameOrAlias() {
        CommandDispatcher dispatcher = dispatcher(new FakeScreens(), Command.of(
                CommandSpec.of("users:prune").alias("prune"), counting()));

        assertEquals(0, handle(dispatcher, "users:prune"));
        assertEquals(0, handle(dispatcher, "prune"));
        assertEquals(2, runs.get());
        assertEquals(1, handle(dispatcher, "Users:prune"));
        assertEquals(1, handle(dispatcher, "users"));
        assertEquals(1, handle(dispatcher, "prune "));
        assertEquals(1, handle(dispatcher, ""));
        assertThrows(DiwanConsoleUnknownCommandException.class,
                () -> call(dispatcher, ""));
        assertEquals(2, runs.get());
    }

    @Test
    void anEmptyCommandLineRunsTheDefaultCommand() {
        CommandDispatcher dispatcher = dispatcher(
                new FakeScreens(), command(CommandDispatcher.LIST_NAME, counting()));

        assertEquals(0, handle(dispatcher));
        assertEquals(1, runs.get());
    }

    @Test
    void theStatusOfACommandIsKeptInItsRangeAndIsOneOutsideIt() {
        CommandDispatcher dispatcher = dispatcher(new FakeScreens(),
                command("low", run -> -1),
                command("high", run -> 256),
                command("top", run -> 255));

        assertEquals(1, handle(dispatcher, "low"));
        assertEquals(1, call(dispatcher, "high"));
        assertEquals(255, handle(dispatcher, "top"));
        assertEquals(255, call(dispatcher, "top"));
    }

    @Test
    void theWordsAfterTheNameReachTheCommandAsTheyWereGiven() {
        List<String> words = new ArrayList<>(Arrays.asList("a", "x"));
        List<List<String>> seen = new ArrayList<>();
        StartStep change = () -> {
            words.set(0, "other");
            words.add("--help");
        };
        CommandDispatcher dispatcher = dispatcher(
                new FakeScreens(), LIMIT, Collections.singletonList(change),
                Command.of(
                        CommandSpec.of("a").input(Argument.required("id", Values.text())),
                        run -> {
                            seen.add(run.tokens());
                            return 0;
                        }));

        assertEquals(0, dispatcher.handle(words, out, err));
        assertEquals(Collections.singletonList(Collections.singletonList("x")), seen);
    }

    @Test
    void nullInputIsRefusedBeforeTheStartSteps() {
        AtomicInteger starts = new AtomicInteger();
        CommandDispatcher dispatcher = dispatcher(
                new FakeScreens(), LIMIT,
                Collections.singletonList(starts::incrementAndGet),
                command("a", counting()));
        List<String> none = Collections.emptyList();
        List<String> holed = Arrays.asList("a", null);

        assertThrows(NullPointerException.class, () -> dispatcher.handle(null, out, err));
        assertThrows(NullPointerException.class, () -> dispatcher.handle(holed, out, err));
        assertThrows(NullPointerException.class, () -> dispatcher.handle(none, null, err));
        assertThrows(NullPointerException.class, () -> dispatcher.handle(none, out, null));
        assertThrows(NullPointerException.class, () -> dispatcher.call(null, none, out, err));
        assertThrows(NullPointerException.class, () -> dispatcher.call("a", null, out, err));
        assertThrows(NullPointerException.class, () -> dispatcher.call("a", holed, out, err));
        assertThrows(NullPointerException.class, () -> dispatcher.call("a", none, null, err));
        assertThrows(NullPointerException.class, () -> dispatcher.call("a", none, out, null));
        assertEquals(0, starts.get());
        assertEquals(0, call(dispatcher, "a"));
        assertEquals(1, starts.get());
    }

    @Test
    void theStartStepsRunOnceWhateverAsksFirst() {
        AtomicInteger starts = new AtomicInteger();
        CommandDispatcher dispatcher = dispatcher(
                new FakeScreens(), LIMIT,
                Collections.singletonList(starts::incrementAndGet),
                command("b", run -> 0), command("a", run -> 0));

        assertEquals(Arrays.asList("a", "b"), dispatcher.commandNames());
        dispatcher.bootstrap();
        handle(dispatcher, "a");
        call(dispatcher, "b");

        assertEquals(1, starts.get());
    }

    @Test
    void aHelpFlagWinsOverWrongAndMissingInput() {
        CommandDispatcher dispatcher = dispatcher(new FakeScreens(), Command.of(
                CommandSpec.of("x").input(Argument.required("id", Values.integer())),
                counting()));

        assertEquals(1, handle(dispatcher, "x", "--bogus"));
        assertEquals("", output.toString());
        assertEquals(0, handle(dispatcher, "x", "--help"));
        assertEquals(0, handle(dispatcher, "x", "--bogus", "-h"));
        assertEquals(0, call(dispatcher, "x", "--help", "--version"));

        assertEquals("help of x" + EOL + "help of x" + EOL + "help of x" + EOL,
                output.toString());
        assertEquals(0, runs.get());
    }

    @Test
    void aVersionFlagPrintsTheVersionAndDoesNotRunTheCommand() {
        CommandDispatcher dispatcher =
                dispatcher(new FakeScreens(), command("x", counting()));

        assertEquals(0, handle(dispatcher, "x", "--version"));
        assertEquals(0, handle(dispatcher, "x", "-V"));

        assertEquals("version" + EOL + "version" + EOL, output.toString());
        assertEquals(0, runs.get());
    }

    @Test
    void aQuietRunDropsAScreen() {
        CommandDispatcher dispatcher =
                dispatcher(new FakeScreens(), command("x", counting()));

        assertEquals(0, handle(dispatcher, "x", "--help", "-q"));
        assertEquals(0, handle(dispatcher, "x", "--version", "-q"));
        assertEquals("", output.toString());
        assertEquals(0, handle(dispatcher, "x", "--help"));
        assertEquals("help of x" + EOL, output.toString());
    }

    @Test
    void withoutScreensTheHelpAndVersionFlagsAreWrongInput() {
        CommandDispatcher dispatcher = dispatcher((Screens) null, command("x", counting()));

        for (String flag : Arrays.asList("--help", "-h", "--version", "-V")) {
            assertThrows(DiwanConsoleWrongInputException.class,
                    () -> call(dispatcher, "x", flag), flag);
            assertEquals(1, handle(dispatcher, "x", flag), flag);
        }
        assertEquals(0, runs.get());
        assertEquals(0, handle(dispatcher, "x", "-q"));
        assertEquals(1, runs.get());
    }

    @Test
    void theLevelFlagsChooseWhatARunShows() {
        List<Boolean> veryVerbose = new ArrayList<>();
        List<Boolean> debug = new ArrayList<>();
        CommandDispatcher dispatcher = dispatcher(new FakeScreens(), command("x", run -> {
            run.output().println("result");
            run.errors().println("warning");
            veryVerbose.add(run.shows(Verbosity.VERY_VERBOSE));
            debug.add(run.shows(Verbosity.DEBUG));
            return 0;
        }));

        handle(dispatcher, "x", "-q", "-v");
        assertEquals("", output.toString());
        assertEquals("warning" + EOL, errors.toString());
        handle(dispatcher, "x", "-vv");

        assertEquals("result" + EOL, output.toString());
        assertEquals(Arrays.asList(false, true), veryVerbose);
        assertEquals(Arrays.asList(false, false), debug);
    }

    @Test
    void anInnerCallWritesToTheSameWritersAndReturnsItsStatus() {
        CommandDispatcher dispatcher = dispatcher(new FakeScreens(),
                command("outer", run -> {
                    run.output().println("before");
                    int status = run.call("inner");
                    run.output().println("after");
                    return status;
                }),
                command("inner", run -> {
                    runs.incrementAndGet();
                    run.output().println("inside");
                    run.errors().println("inner warning");
                    return 7;
                }));

        assertEquals(7, handle(dispatcher, "outer"));

        assertEquals("before" + EOL + "inside" + EOL + "after" + EOL, output.toString());
        assertEquals("inner warning" + EOL, errors.toString());
        assertEquals(1, runs.get());
    }

    @Test
    void aSilentCallRunsTheCommandAndWritesNothingOfIt() {
        CommandDispatcher dispatcher = dispatcher(new FakeScreens(),
                command("outer", run -> {
                    run.output().println("before");
                    int status = run.callSilently("inner");
                    run.output().println("after");
                    return status;
                }),
                command("inner", run -> {
                    runs.incrementAndGet();
                    run.output().println("inside");
                    run.errors().println("inner warning");
                    return 7;
                }));

        assertEquals(7, handle(dispatcher, "outer"));

        assertEquals("before" + EOL + "after" + EOL, output.toString());
        assertEquals("", errors.toString());
        assertEquals(1, runs.get());
    }

    @Test
    void anInnerCallSetsItsOwnLevelAndLeavesTheOuterOneAlone() {
        List<Boolean> innerDebug = new ArrayList<>();
        CommandDispatcher dispatcher = dispatcher(new FakeScreens(),
                command("outer", run -> {
                    run.call("inner", "-q");
                    run.call("inner", "-vvv");
                    run.output().println("outer " + run.shows(Verbosity.VERBOSE));
                    return 0;
                }),
                command("inner", run -> {
                    innerDebug.add(run.shows(Verbosity.DEBUG));
                    run.output().println("inner");
                    return 0;
                }));

        handle(dispatcher, "outer");

        assertEquals("inner" + EOL + "outer false" + EOL, output.toString());
        assertEquals(Arrays.asList(false, true), innerDebug);
    }

    @Test
    void aQuietOuterRunStaysQuietAndStillShowsErrors() {
        CommandDispatcher dispatcher = dispatcher(new FakeScreens(),
                command("outer", run -> run.call("inner", "-vvv")),
                command("inner", run -> {
                    run.output().println("result");
                    run.errors().println("warning " + run.shows(Verbosity.VERBOSE));
                    return 0;
                }));

        handle(dispatcher, "outer", "-q");

        assertEquals("", output.toString());
        assertEquals("warning false" + EOL, errors.toString());
    }

    @Test
    void aCommandThatClosesItsQuietWriterDoesNotTouchTheNextRun() {
        List<Boolean> broken = new ArrayList<>();
        CommandDispatcher dispatcher = dispatcher(new FakeScreens(), command("x", run -> {
            // A closed PrintWriter shows its error only after a write.
            run.output().println("result");
            broken.add(run.output().checkError());
            run.output().close();
            return 0;
        }));

        handle(dispatcher, "x", "-q");
        handle(dispatcher, "x", "-q");

        assertEquals(Arrays.asList(false, false), broken);
    }

    @Test
    void theLevelAfterTheLimitIsRefusedAndTheNextRunWorks() {
        CommandDispatcher dispatcher = dispatcher(new FakeScreens(), LIMIT,
                Collections.emptyList(), loop());

        DiwanConsoleCallTooDeepException refused = assertThrows(
                DiwanConsoleCallTooDeepException.class, () -> call(dispatcher, "loop"));
        assertEquals(LIMIT, refused.limit());
        assertEquals("loop", refused.command());
        assertEquals(LIMIT, runs.get());

        assertEquals(1, handle(dispatcher, "loop"));
        assertEquals(2 * LIMIT, runs.get());
        assertEquals(refused.getMessage() + EOL, errors.toString());
    }

    @Test
    void theLimitIsTheOneTheSettingsHoldAtTheCall() {
        CommandDispatcher dispatcher = dispatcher(new FakeScreens(), 3,
                Collections.emptyList(), loop());

        assertEquals(1, handle(dispatcher, "loop"));

        assertEquals(3, runs.get());
    }

    @Test
    void aHelpFlagAtTheRefusedLevelPrintsNothing() {
        Command helping = command("loop", run -> runs.incrementAndGet() < 3
                ? run.call("loop")
                : run.call("loop", "--help"));

        assertThrows(DiwanConsoleCallTooDeepException.class, () -> call(
                dispatcher(new FakeScreens(), 3, Collections.emptyList(), helping), "loop"));
        assertEquals("", output.toString());

        runs.set(0);
        assertEquals(0, call(
                dispatcher(new FakeScreens(), 4, Collections.emptyList(), helping), "loop"));
        assertEquals("help of loop" + EOL, output.toString());
    }

    @Test
    void endStepsRunOnceAfterACommandLineRunWithItsWordsAndStatus() {
        CommandDispatcher dispatcher = dispatcher(command("x", run -> 3));
        List<String> words = Collections.singletonList("x");
        dispatcher.terminate(words, 0);
        assertTrue(ended.isEmpty());

        int status = dispatcher.handle(words, out, err);
        dispatcher.terminate(words, status);
        dispatcher.terminate(words, status);

        assertEquals(Collections.singletonList("[x] 3"), ended);
    }

    @Test
    void aCallFromCodeHasNoRunToEnd() {
        CommandDispatcher dispatcher = dispatcher(command("x", run -> 0));

        call(dispatcher, "x");
        dispatcher.terminate(null, 0);
        assertTrue(ended.isEmpty());

        handle(dispatcher, "x");
        dispatcher.terminate(null, 0);
        assertEquals(Collections.singletonList("[] 0"), ended);
    }

    @Test
    void aHandleMadeInsideACallLeavesNoRunToEnd() {
        CommandDispatcher[] self = new CommandDispatcher[1];
        self[0] = dispatcher(
                command("outer", run -> handle(self[0], "inner")),
                command("inner", counting()));

        call(self[0], "outer");
        self[0].terminate(null, 0);

        assertEquals(1, runs.get());
        assertTrue(ended.isEmpty());
    }

    @Test
    void terminateInsideACommandDoesNothingAndTheRunCanStillBeEnded() {
        CommandDispatcher[] self = new CommandDispatcher[1];
        List<Integer> endedInside = new ArrayList<>();
        self[0] = dispatcher(command("x", run -> {
            self[0].terminate(null, 9);
            endedInside.add(ended.size());
            return 0;
        }));

        handle(self[0], "x");
        self[0].terminate(null, 0);

        assertEquals(Collections.singletonList(0), endedInside);
        assertEquals(Collections.singletonList("[] 0"), ended);
    }

    @Test
    void aRefusedRunForgetsTheRunThatWasNotEnded() {
        CommandDispatcher dispatcher = dispatcher(command("x", run -> 0));

        handle(dispatcher, "x");
        assertThrows(NullPointerException.class, () -> dispatcher.handle(null, out, err));
        dispatcher.terminate(null, 1);
        handle(dispatcher, "x");
        assertThrows(NullPointerException.class,
                () -> dispatcher.handle(Collections.emptyList(), null, err));
        dispatcher.terminate(null, 1);
        assertTrue(ended.isEmpty());

        handle(dispatcher, "x");
        dispatcher.terminate(null, 0);
        assertEquals(Collections.singletonList("[] 0"), ended);
    }

    @Test
    void eachEndStepGetsItsOwnReadOnlyCopyOfTheWords() {
        List<List<String>> seen = new ArrayList<>();
        EndStep first = (words, status) -> {
            seen.add(words);
            ListChecks.assertRefusesEveryChange(words, "z");
        };
        EndStep second = (words, status) -> seen.add(words);
        CommandDispatcher dispatcher = new CommandDispatcher(
                registry(command("x", run -> 0)), "x", null, Collections.emptyList(),
                Arrays.asList(first, second), Collections.emptyList(), null,
                Settings.defaults());
        List<String> words = new ArrayList<>(Collections.singletonList("x"));

        handle(dispatcher, "x");
        dispatcher.terminate(words, 0);
        words.add("later");

        assertEquals(Collections.singletonList("x"), seen.get(0));
        assertEquals(Collections.singletonList("x"), seen.get(1));
        assertNotSame(seen.get(0), seen.get(1));
    }

    private CommandBody counting() {
        return run -> {
            runs.incrementAndGet();
            return 0;
        };
    }

    private Command loop() {
        return command("loop", run -> {
            runs.incrementAndGet();
            return run.call("loop");
        });
    }

    private int handle(CommandDispatcher dispatcher, String... words) {
        return dispatcher.handle(Arrays.asList(words), out, err);
    }

    private int call(CommandDispatcher dispatcher, String command, String... words) {
        return dispatcher.call(command, Arrays.asList(words), out, err);
    }

    private static Command command(String name, CommandBody body) {
        return Command.of(CommandSpec.of(name), body);
    }

    private static CommandRegistry registry(Command... commands) {
        return CommandRegistry.of(Arrays.asList(commands), Collections.emptyMap());
    }

    private CommandDispatcher dispatcher(Command... commands) {
        return dispatcher(new FakeScreens(), commands);
    }

    private CommandDispatcher dispatcher(Screens screens, Command... commands) {
        return new CommandDispatcher(registry(commands), CommandDispatcher.LIST_NAME, screens,
                Collections.emptyList(), Collections.singletonList(recordEnd),
                Collections.emptyList(), null, Settings.defaults());
    }

    private CommandDispatcher dispatcher(
            Screens screens, int limit, List<StartStep> startSteps, Command... commands) {
        Settings settings = Settings.of(new MapConfigSource(ConfigValues.copyTree(
                Collections.singletonMap(
                        "console", Collections.singletonMap("max_call_depth", limit))), ""));
        List<StartStep> steps = new ArrayList<>();
        // Loaded by the run itself, so the dispatcher cannot have read the depth before.
        steps.add(settings::load);
        steps.addAll(startSteps);
        return new CommandDispatcher(registry(commands), CommandDispatcher.LIST_NAME, screens,
                steps, Collections.singletonList(recordEnd), Collections.emptyList(), null,
                settings);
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
}
