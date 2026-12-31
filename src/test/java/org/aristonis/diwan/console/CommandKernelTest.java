// --- about start ---
// desc: Tests whole runs through the command kernel: lookup, contested names, start and end
//   steps, failures, built-ins off, nested calls and quiet runs.
// outline: CommandKernelTest, Result, handle, command, counting, ordering
// --- about end ---
package org.aristonis.diwan.console;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTimeoutPreemptively;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.io.PrintWriter;
import java.io.StringWriter;
import java.io.Writer;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import org.aristonis.diwan.console.exception.BadDefinitionReason;
import org.aristonis.diwan.console.exception.DiwanConsoleBadDefinitionException;
import org.aristonis.diwan.console.exception.DiwanConsoleCallTooDeepException;
import org.aristonis.diwan.console.exception.DiwanConsoleContestedCommandException;
import org.aristonis.diwan.console.exception.DiwanConsoleReentrantBootstrapException;
import org.aristonis.diwan.console.exception.DiwanConsoleUnknownCommandException;
import org.aristonis.diwan.console.exception.UnknownCommandReason;
import org.aristonis.diwan.console.input.Argument;
import org.aristonis.diwan.console.input.Option;
import org.aristonis.diwan.console.input.Values;
import org.aristonis.diwan.console.internal.LeakChecks;
import org.aristonis.diwan.contracts.error.DiwanCoreErrorCode;
import org.aristonis.diwan.contracts.error.DiwanException;
import org.junit.jupiter.api.Test;

class CommandKernelTest {

    private static final String EOL = System.lineSeparator();
    private static final String SECRET = "zqxsecret";
    private static final int LIMIT = 16;
    private static final int STATUS_OUT_OF_RANGE = 256;
    private static final int UNREAD = 7;

    @Test
    void aCommandRunsByItsNameOrAlias() {
        AtomicInteger runs = new AtomicInteger();
        Command prune = counting(CommandSpec.of("users:prune").alias("prune"), runs);
        CommandKernel kernel = CommandKernel.builder("shop", "1").add(prune).build();

        assertEquals(0, handle(kernel, "users:prune").status());
        assertEquals(1, runs.get());
        assertEquals(0, handle(kernel, "prune").status());
        assertEquals(2, runs.get());
    }

    @Test
    void anotherCaseAPrefixOrAPaddedNameIsUnknown() {
        AtomicInteger runs = new AtomicInteger();
        CommandKernel kernel = CommandKernel.builder("shop", "1")
                .add(counting(CommandSpec.of("users:prune"), runs))
                .build();

        for (String name : Arrays.asList("Users:prune", "user", "users:prune ", "")) {
            assertEquals(1, handle(kernel, name).status(), name);
            assertThrows(
                    DiwanConsoleUnknownCommandException.class,
                    () -> kernel.call(name, List.of(), sink()),
                    name);
        }
        assertEquals(0, runs.get());
    }

    @Test
    void anEmptyWordAsAnArgumentNamesNoCommandAndNoBlock() {
        CommandKernel kernel = CommandKernel.builder("shop", "1").build();

        for (String screen : Arrays.asList("help", "list")) {
            Result result = handle(kernel, screen, "");

            assertEquals(1, result.status(), screen);
            assertEquals("", result.output(), screen);
            String sentence = screen.equals("help")
                    ? "unknown command" : "no command group with that name";
            assertTrue(result.errors().contains(sentence), result.errors());
        }
    }

    @Test
    void anEmptyTextDefaultIsShownAsTwoQuotes() {
        Command command = Command.of(
                CommandSpec.of("x").input(Option.value("tag", Values.text(), "")),
                run -> 0);
        CommandKernel kernel = CommandKernel.builder("shop", "1").add(command).build();

        Result result = handle(kernel, "help", "x");

        assertTrue(result.output().contains("[default: \"\"]"), result.output());
    }

    @Test
    void noWordsRunTheList() {
        CommandKernel kernel = CommandKernel.builder("shop", "2.4.0")
                .add(counting(CommandSpec.of("users:prune"), new AtomicInteger()))
                .build();

        Result empty = handle(kernel);

        assertEquals(0, empty.status());
        assertEquals(handle(kernel, "list").output(), empty.output());
        assertTrue(empty.output().startsWith("shop 2.4.0" + EOL), empty.output());
        assertTrue(empty.output().contains("users:prune"), empty.output());
    }

    @Test
    void aNameThatTwoCommandsClaimRunsNeitherAndPointsToTheCheck() {
        AtomicInteger seeds = new AtomicInteger();
        AtomicInteger loads = new AtomicInteger();
        CommandKernel kernel = CommandKernel.builder("shop", "1")
                .add(
                        counting(CommandSpec.of("db:seed"), seeds),
                        counting(CommandSpec.of("data:load").alias("db:seed"), loads))
                .build();

        Result clash = handle(kernel, "db:seed");

        assertEquals(1, clash.status());
        assertTrue(
                clash.errors().endsWith("more than one command claims the name db:seed: db:seed,"
                        + " data:load; run console:check for details" + EOL),
                clash.errors());
        assertEquals(0, seeds.get());
        assertEquals(0, loads.get());
        assertEquals(0, handle(kernel, "data:load").status());
        assertEquals(1, loads.get());
        assertFalse(kernel.commandNames().contains("db:seed"));

        Result check = handle(kernel, "console:check");

        assertEquals(1, check.status());
        assertTrue(
                check.output().contains("ERROR  name \"db:seed\" is claimed by 2 commands:"),
                check.output());
    }

    @Test
    void oneCommandAddedTwiceRunsNormally() {
        AtomicInteger runs = new AtomicInteger();
        Command command = counting(CommandSpec.of("db:seed"), runs);
        CommandKernel kernel =
                CommandKernel.builder("shop", "1").add(command, command).build();

        assertEquals(0, handle(kernel, "db:seed").status());

        assertEquals(1, runs.get());
    }

    @Test
    void aCommandWhoseNamesAreAllContestedIsNotListedButChecked() {
        CommandKernel kernel = CommandKernel.builder("shop", "1")
                .add(
                        counting(CommandSpec.of("a:one").description("first"),
                                new AtomicInteger()),
                        counting(CommandSpec.of("a:one").description("second"),
                                new AtomicInteger()))
                .build();

        assertFalse(handle(kernel, "list").output().contains("a:one"));
        assertTrue(handle(kernel, "console:check").output().contains("second"));
    }

    @Test
    void aContestedNameCarriesTheMainNamesOfItsClaimants() {
        CommandKernel kernel = CommandKernel.builder("shop", "1")
                .add(
                        counting(CommandSpec.of("db:seed"), new AtomicInteger()),
                        counting(CommandSpec.of("data:load").alias("db:seed"),
                                new AtomicInteger()))
                .build();

        DiwanConsoleContestedCommandException thrown = assertThrows(
                DiwanConsoleContestedCommandException.class,
                () -> kernel.call("db:seed", List.of(), sink()));

        assertEquals("db:seed", thrown.command());
        assertEquals(List.of("db:seed", "data:load"), thrown.claimants());
    }

    @Test
    void aFlagBeforeTheCommandNameIsNamedAsThatMistakeAndNotWritten() {
        AtomicInteger runs = new AtomicInteger();
        CommandKernel kernel = CommandKernel.builder("shop", "1")
                .add(counting(CommandSpec.of("x"), runs))
                .build();

        Result result = handle(kernel, "--zqx", "x");
        DiwanConsoleUnknownCommandException thrown = assertThrows(
                DiwanConsoleUnknownCommandException.class,
                () -> kernel.call("--zqx", List.of(), sink()));

        assertEquals(1, result.status());
        assertEquals("diwan.console.UNKNOWN_COMMAND: unknown command; flags stand after the"
                + " command name" + EOL, result.errors());
        assertEquals(UnknownCommandReason.FLAG_BEFORE_COMMAND, thrown.reason());
        assertEquals("", thrown.command());
        assertEquals(0, runs.get());
    }

    @Test
    void anUnknownGroupOfTheListIsNamedAsThatMistakeAndNotWritten() {
        CommandKernel kernel = CommandKernel.builder("shop", "1").build();

        Result result = handle(kernel, "list", "zqx");
        DiwanConsoleUnknownCommandException thrown = assertThrows(
                DiwanConsoleUnknownCommandException.class,
                () -> kernel.call("list", List.of("zqx"), sink()));

        assertEquals(1, result.status());
        assertEquals("diwan.console.UNKNOWN_COMMAND: no command group with that name" + EOL,
                result.errors());
        assertEquals(UnknownCommandReason.NO_SUCH_GROUP, thrown.reason());
        assertEquals("", thrown.command());
    }

    @Test
    void theArgumentsAfterAnUnknownCommandNameAreNeverShown() {
        CommandKernel kernel = CommandKernel.builder("shop", "1").build();
        List<String> later = List.of("zqxfirst", "--password=" + SECRET, "zqxlast");

        Result result = handle(kernel, "deploy", later.get(0), later.get(1), later.get(2));
        DiwanConsoleUnknownCommandException thrown = assertThrows(
                DiwanConsoleUnknownCommandException.class,
                () -> kernel.call("deploy", later, sink()));

        assertEquals(1, result.status());
        assertEquals("diwan.console.UNKNOWN_COMMAND: unknown command deploy" + EOL,
                result.errors());
        assertEquals("", result.output());
        LeakChecks.assertHoldsNowhere(thrown, "zqxfirst", SECRET, "zqxlast");
    }

    @Test
    void aDashWordThatIsRefusedTellsHowToGiveItAsAnArgument() {
        AtomicInteger seen = new AtomicInteger(UNREAD);
        CommandKernel kernel = CommandKernel.builder("shop", "1").add(ordering(seen)).build();

        Result single = handle(kernel, "order", "Tea", "-1");
        Result joined = handle(kernel, "order", "Tea", "-12");

        assertEquals(1, single.status());
        assertEquals("diwan.console.WRONG_INPUT: unknown option at position 2;"
                + " to give it as an argument, "
                + "write -- after the options, then the word" + EOL, single.errors());
        assertEquals(1, joined.status());
        assertEquals("diwan.console.WRONG_INPUT: the word at position 2 joins short options,"
                + " give each one as its own word; to give it as an argument, "
                + "write -- after the options, then the word"
                + EOL, joined.errors());
        assertEquals(UNREAD, seen.get());
    }

    @Test
    void aDashWordAfterTwoDashesIsReadAsAnArgument() {
        AtomicInteger seen = new AtomicInteger(UNREAD);
        CommandKernel kernel = CommandKernel.builder("shop", "1").add(ordering(seen)).build();

        Result result = handle(kernel, "order", "Tea", "--", "-1");

        assertEquals(0, result.status(), result.errors());
        assertEquals(-1, seen.get());
    }

    @Test
    void aNameOrAliasOfTheLibraryGroupIsRefusedWithAndWithoutBuiltIns() {
        for (CommandSpec spec : Arrays.asList(
                CommandSpec.of("console:mine"),
                CommandSpec.of("mine").alias("console:mine"))) {
            for (boolean builtIns : new boolean[] {true, false}) {
                CommandKernel.Builder builder = CommandKernel.builder("shop", "1")
                        .add(counting(spec, new AtomicInteger()))
                        .defaultCommand(spec.name());
                if (!builtIns) {
                    builder.withoutBuiltIns();
                }

                DiwanConsoleBadDefinitionException thrown = assertThrows(
                        DiwanConsoleBadDefinitionException.class, builder::build);

                assertEquals("console:mine", thrown.name());
                assertEquals(BadDefinitionReason.RESERVED_NAME, thrown.reason());
            }
        }
    }

    @Test
    void theWordConsoleAndGroupsThatOnlyStartLikeItStayFree() {
        CommandKernel kernel = CommandKernel.builder("shop", "1")
                .add(
                        counting(CommandSpec.of("console"), new AtomicInteger()),
                        counting(CommandSpec.of("consoles:x"), new AtomicInteger()))
                .build();

        assertEquals(0, handle(kernel, "console").status());
        assertEquals(0, handle(kernel, "consoles:x").status());
    }

    @Test
    void theCheckCountsOnlyTheCommandsOfTheApplication() {
        CommandKernel kernel = CommandKernel.builder("shop", "1")
                .add(
                        counting(CommandSpec.of("a").description("A"), new AtomicInteger()),
                        counting(CommandSpec.of("b").description("B"), new AtomicInteger()))
                .build();

        assertEquals("No problems in 2 commands." + EOL,
                handle(kernel, "console:check").output());
    }

    @Test
    void aCheckedExceptionOfAStartStepKeepsTheKernelFailed() {
        IOException broken = new IOException(SECRET);
        AtomicInteger starts = new AtomicInteger();
        CommandKernel kernel = CommandKernel.builder("shop", "1")
                .atBootstrap(() -> {
                    starts.incrementAndGet();
                    throw broken;
                })
                .build();

        Result first = handle(kernel, "version");
        DiwanException thrown = assertThrows(DiwanException.class, kernel::bootstrap);

        assertEquals(1, first.status());
        assertEquals("java.io.IOException" + EOL, first.errors());
        assertSame(broken, thrown.getCause());
        assertEquals(1, starts.get());
    }

    @Test
    void aCheckedExceptionOfAnEndStepIsReportedAndTheNextOneRuns() {
        IOException broken = new IOException(SECRET);
        List<Throwable> received = new ArrayList<>();
        AtomicInteger ends = new AtomicInteger();
        CommandKernel kernel = CommandKernel.builder("shop", "1")
                .atTerminate((words, status) -> {
                    throw broken;
                })
                .atTerminate((words, status) -> ends.incrementAndGet())
                .onFailure(received::add)
                .build();

        handle(kernel, "version");
        kernel.terminate(List.of("version"), 0);

        assertEquals(List.of(broken), received);
        assertEquals(1, ends.get());
    }

    @Test
    void noHintPointsToACheckThatCannotRun() {
        Command first = counting(CommandSpec.of("a"), new AtomicInteger());
        Command second = counting(CommandSpec.of("a"), new AtomicInteger());
        CommandKernel kernel = CommandKernel.builder("shop", "1")
                .add(first, second)
                .withoutBuiltIns()
                .defaultCommand("a")
                .build();

        Result result = handle(kernel, "a");

        assertEquals(1, result.status());
        assertTrue(result.errors().contains("the name a: a, a"), result.errors());
        assertFalse(result.errors().contains("console:check"), result.errors());
    }

    @Test
    void aKernelWithoutBuiltInsHoldsExactlyTheNamesOfItsCommands() {
        CommandKernel kernel = CommandKernel.builder("shop", "1")
                .add(
                        counting(CommandSpec.of("b"), new AtomicInteger()),
                        counting(CommandSpec.of("a"), new AtomicInteger()))
                .withoutBuiltIns()
                .defaultCommand("a")
                .build();

        assertEquals(List.of("a", "b"), kernel.commandNames());
        assertEquals(1, handle(kernel, "list").status());
    }

    @Test
    void aStartStepRunsOnceAndItsFailureStays() {
        AtomicInteger starts = new AtomicInteger();
        CommandKernel kernel = CommandKernel.builder("shop", "1")
                .atBootstrap(() -> {
                    starts.incrementAndGet();
                    throw new IllegalStateException(SECRET);
                })
                .build();

        Result first = handle(kernel, "list");
        Result second = handle(kernel, "list");

        assertEquals(1, first.status());
        assertEquals("java.lang.IllegalStateException" + EOL, first.errors());
        assertEquals(first, second);
        assertEquals(1, starts.get());
    }

    @Test
    void aStartStepThatCallsTheKernelGetsAUsageErrorAndDoesNotHang() {
        AtomicReference<CommandKernel> built = new AtomicReference<>();
        AtomicReference<DiwanException> refused = new AtomicReference<>();
        built.set(CommandKernel.builder("shop", "1")
                .atBootstrap(() -> refused.set(
                        assertThrows(DiwanException.class, () -> built.get().commandNames())))
                .build());

        assertTimeoutPreemptively(Duration.ofSeconds(10), () -> built.get().bootstrap());

        assertEquals(DiwanConsoleReentrantBootstrapException.class, refused.get().getClass());
    }

    @Test
    void aFailingEndStepIsReportedAndTheNextOneRuns() {
        IllegalStateException broken = new IllegalStateException(SECRET);
        List<Throwable> received = new ArrayList<>();
        AtomicInteger ends = new AtomicInteger();
        CommandKernel kernel = CommandKernel.builder("shop", "1")
                .atTerminate((words, status) -> {
                    throw broken;
                })
                .atTerminate((words, status) -> ends.incrementAndGet())
                .onFailure(received::add)
                .build();

        assertEquals(0, handle(kernel, "version").status());
        kernel.terminate(List.of("version"), 0);

        assertEquals(List.of(broken), received);
        assertEquals(1, ends.get());
    }

    @Test
    void noEndStepRunsAfterARunThatWasRefused() {
        AtomicInteger ends = new AtomicInteger();
        CommandKernel kernel = CommandKernel.builder("shop", "1")
                .atTerminate((words, status) -> ends.incrementAndGet())
                .build();
        handle(kernel, "version");

        assertThrows(NullPointerException.class, () -> kernel.handle(null, sink(), sink()));
        kernel.terminate(null, 1);

        assertEquals(0, ends.get());
    }

    @Test
    void aForeignExceptionIsOneLineWithItsClassNameAndAWrappedErrorForCode() {
        NullPointerException broken = new NullPointerException(SECRET);
        List<Throwable> received = new ArrayList<>();
        CommandKernel kernel = CommandKernel.builder("shop", "1")
                .add(Command.of(CommandSpec.of("x"), run -> {
                    throw broken;
                }))
                .onFailure(received::add)
                .build();

        Result result = handle(kernel, "x");
        DiwanException thrown = assertThrows(
                DiwanException.class, () -> kernel.call("x", List.of(), sink()));

        assertEquals(1, result.status());
        assertEquals("java.lang.NullPointerException" + EOL, result.errors());
        assertEquals(List.of(broken), received);
        assertSame(DiwanCoreErrorCode.UNKNOWN, thrown.errorCode());
        assertSame(broken, thrown.getCause());
        assertEquals("java.lang.NullPointerException", thrown.context().get("causeType"));
        assertFalse(thrown.getMessage().contains(SECRET), thrown.getMessage());
    }

    @Test
    void aQuietRunThatFailsStillWritesTheClassNameAndNothingElse() {
        CommandKernel kernel = CommandKernel.builder("shop", "1")
                .add(Command.of(CommandSpec.of("x"), run -> {
                    throw new IllegalStateException(SECRET);
                }))
                .build();

        Result result = handle(kernel, "x", "-q");

        assertEquals(1, result.status());
        assertEquals("", result.output());
        assertEquals("java.lang.IllegalStateException" + EOL, result.errors());
    }

    @Test
    void withoutBuiltInsTheHelpAndVersionFlagsAreRefusedAndQuietIsNot() {
        AtomicInteger runs = new AtomicInteger();
        CommandKernel kernel = CommandKernel.builder("shop", "1")
                .add(counting(CommandSpec.of("x"), runs))
                .withoutBuiltIns()
                .defaultCommand("x")
                .build();

        for (String flag : Arrays.asList("--help", "-h", "--version", "-V")) {
            assertEquals(1, handle(kernel, "x", flag).status(), flag);
        }
        assertEquals(0, runs.get());
        assertEquals(0, handle(kernel, "x", "-q").status());
        assertEquals(1, runs.get());
    }

    @Test
    void aFlushThatFailsNeverReplacesAnError() {
        AssertionError passing = new AssertionError("passing");
        IllegalStateException broken = new IllegalStateException(SECRET);
        List<Throwable> received = new ArrayList<>();
        CommandKernel kernel = CommandKernel.builder("shop", "1")
                .add(Command.of(CommandSpec.of("x"), run -> {
                    throw passing;
                }))
                .onFailure(received::add)
                .build();
        PrintWriter output = new PrintWriter(failingOnFlush(broken));

        assertSame(passing, assertThrows(
                AssertionError.class,
                () -> kernel.handle(List.of("x"), output, sink())));
        assertSame(passing, assertThrows(
                AssertionError.class,
                () -> kernel.call("x", List.of(), output, sink())));

        assertEquals(List.of(broken, broken), received);
    }

    @Test
    void aCommandThatCallsItselfStopsAtTheLimit() {
        for (boolean silent : new boolean[] {false, true}) {
            AtomicInteger entries = new AtomicInteger();
            Command loop = Command.of(CommandSpec.of("loop"), run -> {
                entries.incrementAndGet();
                return silent ? run.callSilently("loop") : run.call("loop");
            });
            CommandKernel kernel = CommandKernel.builder("shop", "1").add(loop).build();

            Result result = handle(kernel, "loop");

            assertEquals(1, result.status());
            assertEquals(LIMIT, entries.get());
            assertEquals(1, result.errors().lines().count(), result.errors());
            DiwanConsoleCallTooDeepException thrown = assertThrows(
                    DiwanConsoleCallTooDeepException.class,
                    () -> kernel.call("loop", List.of(), sink()));
            assertEquals(LIMIT, thrown.limit());
            assertEquals(kernel.maxCallDepth(), thrown.limit());
            assertEquals(thrown.getMessage() + EOL, result.errors());
            assertEquals(2 * LIMIT, entries.get());
            assertEquals(0, handle(kernel, "version").status());
        }
    }

    @Test
    void anInnerStatusOutOfRangeReachesTheCallingCommandAsOne() {
        AtomicInteger seen = new AtomicInteger();
        CommandKernel kernel = CommandKernel.builder("shop", "1")
                .add(
                        Command.of(CommandSpec.of("inner"), run -> STATUS_OUT_OF_RANGE),
                        Command.of(CommandSpec.of("outer"), run -> {
                            seen.set(run.call("inner"));
                            return 0;
                        }))
                .build();

        assertEquals(0, handle(kernel, "outer").status());

        assertEquals(1, seen.get());
    }

    @Test
    void aQuietRunThatClosesItsWriterDoesNotTouchTheNextRun() {
        List<Boolean> broken = new ArrayList<>();
        Command command = Command.of(CommandSpec.of("x"), run -> {
            // A closed PrintWriter shows its error only after a write.
            run.output().println("result");
            broken.add(run.output().checkError());
            run.output().close();
            return 0;
        });
        CommandKernel kernel = CommandKernel.builder("shop", "1").add(command).build();

        handle(kernel, "x", "-q");
        handle(kernel, "x", "-q");

        assertEquals(List.of(false, false), broken);
    }

    @Test
    void aLevelFlagOfAnInnerCallDoesNotChangeTheOuterRun() {
        Command inner = Command.of(CommandSpec.of("inner"), run -> {
            run.output().println("debug " + run.shows(Verbosity.DEBUG));
            run.errors().println("warning");
            return 0;
        });
        Command outer = Command.of(CommandSpec.of("outer"), run -> {
            run.call("inner", "-q");
            run.call("inner", "-vvv");
            run.output().println("outer verbose " + run.shows(Verbosity.VERBOSE));
            return 0;
        });
        CommandKernel kernel =
                CommandKernel.builder("shop", "1").add(inner, outer).build();

        Result normal = handle(kernel, "outer");
        Result quiet = handle(kernel, "outer", "-q");

        assertEquals("debug true" + EOL + "outer verbose false" + EOL, normal.output());
        assertEquals("warning" + EOL + "warning" + EOL, normal.errors());
        assertEquals("", quiet.output());
        assertEquals("warning" + EOL + "warning" + EOL, quiet.errors());
    }

    private record Result(int status, String output, String errors) {
    }

    private static Result handle(CommandKernel kernel, String... words) {
        StringWriter output = new StringWriter();
        StringWriter errors = new StringWriter();
        int status = kernel.handle(
                Arrays.asList(words), new PrintWriter(output), new PrintWriter(errors));
        return new Result(status, output.toString(), errors.toString());
    }

    private static Command counting(CommandSpec spec, AtomicInteger runs) {
        return Command.of(spec, run -> {
            runs.incrementAndGet();
            return 0;
        });
    }

    private static Command ordering(AtomicInteger seen) {
        Argument<String> drink = Argument.required("drink", Values.text());
        Argument<Integer> count = Argument.required("count", Values.integer());
        return Command.of(CommandSpec.of("order").input(drink, count), run -> {
            seen.set(run.get(count));
            return 0;
        });
    }

    private static PrintWriter sink() {
        return new PrintWriter(new StringWriter());
    }

    private static Writer failingOnFlush(RuntimeException failure) {
        return new Writer() {
            @Override
            public void write(char[] buffer, int offset, int length) {
            }

            @Override
            public void flush() {
                throw failure;
            }

            @Override
            public void close() {
            }
        };
    }
}
