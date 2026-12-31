// --- about start ---
// desc: Tests the failure line, the wrapping, the flush, failed start and end steps and the
//   errors that pass through the command dispatcher.
// outline: CommandDispatcherFailureTest, ProbeWriter, depthOf, logged, sneakyThrow
// --- about end ---
package org.aristonis.diwan.console.internal.kernel;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.PrintWriter;
import java.io.Writer;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Consumer;
import java.util.logging.Handler;
import java.util.logging.LogRecord;
import java.util.logging.Logger;
import org.aristonis.diwan.console.EndStep;
import org.aristonis.diwan.console.StartStep;
import org.aristonis.diwan.console.Command;
import org.aristonis.diwan.console.CommandBody;
import org.aristonis.diwan.console.CommandSpec;
import org.aristonis.diwan.console.exception.DiwanConsoleCommandFailedException;
import org.aristonis.diwan.console.exception.DiwanConsoleContestedCommandException;
import org.aristonis.diwan.console.input.Argument;
import org.aristonis.diwan.console.input.Values;
import org.aristonis.diwan.console.internal.config.MapConfigSource;
import org.aristonis.diwan.console.internal.config.Settings;
import org.aristonis.diwan.contracts.config.ConfigValues;
import org.aristonis.diwan.contracts.error.DiwanCoreErrorCode;
import org.aristonis.diwan.contracts.error.DiwanException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.parallel.ResourceLock;

@ResourceLock("org.aristonis.diwan.console.logging")
class CommandDispatcherFailureTest {

    private static final String EOL = System.lineSeparator();
    private static final String SECRET = "zqxsecret";
    private static final String STATE = "java.lang.IllegalStateException";
    private static final String LOGGER = "org.aristonis.diwan.console";
    private static final String LOG_TEXT =
            "A console run had a failure that was not handed over: ";

    private final ProbeWriter output = new ProbeWriter();
    private final ProbeWriter errors = new ProbeWriter();
    private final PrintWriter out = new PrintWriter(output);
    private final PrintWriter err = new PrintWriter(errors);
    private final List<Throwable> received = new ArrayList<>();
    private final AtomicInteger ends = new AtomicInteger();

    @Test
    void aForeignExceptionGivesOneLineWithItsClassNameAndReachesTheReceiver() {
        IllegalStateException cause = new IllegalStateException(SECRET);
        Command command = Command.of(
                CommandSpec.of("x").input(Argument.list("rest", Values.text())),
                run -> {
                    throw cause;
                });
        CommandDispatcher dispatcher = dispatcher(received::add, command);

        assertEquals(1, handle(dispatcher, "x", "--", SECRET));

        assertEquals(STATE + EOL, errors.text());
        assertEquals("", output.text());
        assertEquals(Collections.singletonList(cause), received);
        assertTrue(output.flushes > 0);
        assertTrue(errors.flushes > 0);
    }

    @Test
    void aCallerFromCodeGetsAForeignExceptionWrappedAndNoLine() {
        IllegalStateException cause = new IllegalStateException(SECRET);
        CommandDispatcher dispatcher = dispatcher(received::add, failing(cause));

        DiwanException thrown =
                assertThrows(DiwanException.class, () -> call(dispatcher, "x"));

        assertWraps(cause, thrown);
        assertEquals("", errors.text());
        assertTrue(received.isEmpty());
        assertTrue(errors.flushes > 0);
    }

    @Test
    void aCodedErrorGivesItsMessageAsTheLineAndReachesACallerUnchanged() {
        DiwanException coded = coded();
        CommandDispatcher dispatcher = dispatcher(null, failing(coded));

        assertEquals(1, handle(dispatcher, "x"));
        assertEquals(coded.getMessage() + EOL, errors.text());
        assertSame(coded, assertThrows(DiwanException.class, () -> call(dispatcher, "x")));
    }

    @Test
    void anUnknownWordThatIsNoCommandNameIsNotWritten() {
        CommandDispatcher dispatcher = dispatcher(null, failing(coded()));

        assertEquals(1, handle(dispatcher, "x\u001b[31m"));

        assertEquals(1, errors.text().split("\\R").length);
        assertFalse(errors.text().contains("\u001b"), errors.text());
        assertFalse(errors.text().contains("31m"), errors.text());
    }

    @Test
    void aContestedNameFailsOnBothWays() {
        CommandDispatcher dispatcher = dispatcher(null,
                command("db:seed", run -> 0),
                Command.of(CommandSpec.of("data:load").alias("db:seed"), run -> 0));

        assertEquals(1, handle(dispatcher, "db:seed"));
        DiwanConsoleContestedCommandException thrown = assertThrows(
                DiwanConsoleContestedCommandException.class,
                () -> call(dispatcher, "db:seed"));
        assertEquals(thrown.getMessage() + EOL, errors.text());
        assertEquals(0, call(dispatcher, "data:load"));
    }

    @Test
    void anInterruptedCommandKeepsTheThreadInterrupted() {
        CommandDispatcher dispatcher = dispatcher(null, command("x", run -> {
            throw new InterruptedException(SECRET);
        }));

        assertEquals(1, handle(dispatcher, "x"));
        assertTrue(Thread.interrupted());
        assertThrows(DiwanException.class, () -> call(dispatcher, "x"));
        assertTrue(Thread.interrupted());
    }

    @Test
    void aFlushThatFailsAfterSuccessGivesStatusOneAndOneLine() {
        IllegalStateException broken = new IllegalStateException(SECRET);
        output.onFlush = broken;
        CommandDispatcher dispatcher = dispatcher(received::add, command("x", run -> 0));

        List<LogRecord> records = logged(() -> assertEquals(1, handle(dispatcher, "x")));

        assertEquals(STATE + EOL, errors.text());
        assertEquals(Collections.singletonList(broken), received);
        assertTrue(records.isEmpty());
        assertTrue(errors.flushes > 1);
    }

    @Test
    void aFlushThatFailsWithoutAReceiverStillLeavesOneLine() {
        output.onFlush = new IllegalStateException(SECRET);
        CommandDispatcher dispatcher = dispatcher(null, command("x", run -> 0));

        assertEquals(1, handle(dispatcher, "x"));

        assertEquals(STATE + EOL, errors.text());
    }

    @Test
    void aFlushThatFailsAfterSuccessIsAWrappedErrorForACallerFromCode() {
        IllegalStateException broken = new IllegalStateException(SECRET);
        output.onFlush = broken;
        CommandDispatcher dispatcher = dispatcher(null, command("x", run -> 0));

        DiwanException thrown =
                assertThrows(DiwanException.class, () -> call(dispatcher, "x"));

        assertWraps(broken, thrown);
        assertTrue(errors.flushes > 0);
    }

    @Test
    void aFailingFlushNeverReplacesTheFailureOfTheCommand() {
        DiwanException coded = coded();
        IllegalStateException broken = new IllegalStateException(SECRET);
        output.onFlush = broken;
        CommandDispatcher dispatcher = dispatcher(received::add, failing(coded));

        DiwanException thrown =
                assertThrows(DiwanException.class, () -> call(dispatcher, "x"));
        assertSame(coded, thrown);
        assertEquals(0, coded.getSuppressed().length);
        assertFalse(coded.getMessage().contains(SECRET));
        assertFalse(coded.context().toString().contains(SECRET));
        assertEquals(Collections.singletonList(broken), received);

        received.clear();
        assertEquals(1, handle(dispatcher, "x"));
        assertEquals(coded.getMessage() + EOL, errors.text());
        assertEquals(Arrays.asList(coded, broken), received);
    }

    @Test
    void aWriterThatThrowsOnTheFailureLineDoesNotEscapeHandle() {
        IllegalArgumentException writing = new IllegalArgumentException(SECRET);
        errors.onWrite = writing;
        IllegalStateException cause = new IllegalStateException(SECRET);
        CommandDispatcher dispatcher = dispatcher(received::add, failing(cause));

        assertEquals(1, handle(dispatcher, "x"));

        assertEquals(Arrays.asList(writing, cause), received);
    }

    @Test
    void anErrorPassesUnchangedAfterBothWritersWereFlushed() {
        AssertionError error = new AssertionError("command");
        IllegalStateException broken = new IllegalStateException(SECRET);
        output.onFlush = broken;
        // One level only, so a level that is not counted back refuses the next run.
        Settings oneLevel = depthOf(1);
        CommandDispatcher dispatcher = new CommandDispatcher(
                registry(command("x", run -> {
                    throw error;
                }), command("ok", run -> 0)),
                "x", null, Collections.singletonList(oneLevel::load), Collections.emptyList(),
                Collections.emptyList(), received::add, oneLevel);

        assertSame(error, assertThrows(AssertionError.class, () -> handle(dispatcher, "x")));
        assertEquals(1, errors.flushes);
        assertSame(error, assertThrows(AssertionError.class, () -> call(dispatcher, "x")));
        assertEquals(2, errors.flushes);
        assertEquals(Arrays.asList(broken, broken), received);
        assertEquals("", errors.text());

        output.onFlush = null;
        assertEquals(0, handle(dispatcher, "ok"));
    }

    @Test
    void anErrorOfAFlushOrTheReceiverDoesNotReplaceTheErrorOfACommand() {
        AssertionError passing = new AssertionError("command");
        Command command = command("x", run -> {
            throw passing;
        });
        output.onFlush = new AssertionError("flush");
        CommandDispatcher flushing = dispatcher(null, command);

        assertSame(passing, assertThrows(AssertionError.class, () -> handle(flushing, "x")));
        assertSame(passing, assertThrows(AssertionError.class, () -> call(flushing, "x")));
        assertEquals(2, errors.flushes);

        output.onFlush = new IllegalStateException(SECRET);
        CommandDispatcher reporting = dispatcher(failure -> {
            throw new AssertionError("receiver");
        }, command);

        assertSame(passing, assertThrows(AssertionError.class, () -> handle(reporting, "x")));
        assertSame(passing, assertThrows(AssertionError.class, () -> call(reporting, "x")));
    }

    @Test
    void aLineLostByAClosedWriterIsLoggedAndTheStatusStaysOne() {
        CommandDispatcher dispatcher =
                dispatcher(null, failing(new IllegalStateException(SECRET)));
        err.close();

        List<LogRecord> records = logged(() -> assertEquals(1, handle(dispatcher, "x")));

        assertEquals(1, records.size());
        assertEquals(LOG_TEXT + STATE, records.get(0).getMessage());
    }

    @Test
    void anErrorOfAFlushAfterSuccessPasses() {
        AssertionError error = new AssertionError("flush");
        output.onFlush = error;
        CommandDispatcher dispatcher = dispatcher(null, command("x", run -> 0));

        assertSame(error, assertThrows(AssertionError.class, () -> handle(dispatcher, "x")));
        assertSame(error, assertThrows(AssertionError.class, () -> call(dispatcher, "x")));
        assertTrue(errors.flushes > 0);
    }

    @Test
    void aFailedInnerCallReachesTheOuterCommandAndTheDepthIsRestored() {
        IllegalStateException cause = new IllegalStateException(SECRET);
        List<DiwanException> caught = new ArrayList<>();
        Settings twoLevels = depthOf(2);
        CommandDispatcher dispatcher = new CommandDispatcher(
                registry(failing(cause), command("outer", run -> {
                    for (int i = 0; i < 3; i++) {
                        caught.add(assertThrows(DiwanException.class, () -> run.call("x")));
                    }
                    return 0;
                })),
                "x", null, Collections.singletonList(twoLevels::load), Collections.emptyList(),
                Collections.emptyList(), null, twoLevels);

        assertEquals(0, handle(dispatcher, "outer"));

        assertEquals(3, caught.size());
        caught.forEach(thrown -> assertWraps(cause, thrown));
        assertEquals("", errors.text());
    }

    @Test
    void aFailedStartGivesItsLineAndRunsNoEndStep() {
        IllegalStateException cause = new IllegalStateException(SECRET);
        CommandDispatcher dispatcher = starting(() -> {
            throw cause;
        });

        assertEquals(1, handle(dispatcher, "x"));
        dispatcher.terminate(null, 1);

        assertEquals(STATE + EOL, errors.text());
        assertEquals(0, ends.get());
        assertWraps(cause,
                assertThrows(DiwanException.class, () -> call(dispatcher, "x")));
        assertThrows(DiwanException.class, dispatcher::commandNames);

        CommandDispatcher working = starting(() -> { });
        handle(working, "x");
        working.terminate(null, 0);
        assertEquals(1, ends.get());
    }

    @Test
    void aStoredStartFailureStaysTheSameObjectWhileAFlushFails() {
        DiwanException coded = coded();
        output.onFlush = new IllegalStateException(SECRET);
        CommandDispatcher dispatcher = starting(() -> {
            throw coded;
        });

        List<LogRecord> records = logged(() -> {
            for (int i = 0; i < 3; i++) {
                assertSame(coded,
                        assertThrows(DiwanException.class, () -> call(dispatcher, "x")));
            }
        });

        assertEquals(0, coded.getSuppressed().length);
        assertEquals(3, records.size());
    }

    @Test
    void aFailedEndStepDoesNotStopTheNextAndReachesTheReceiver() {
        IllegalStateException failure = new IllegalStateException(SECRET);
        CommandDispatcher dispatcher = ending(received::add,
                (words, status) -> {
                    throw failure;
                },
                (words, status) -> ends.incrementAndGet());

        handle(dispatcher, "x");
        dispatcher.terminate(null, 0);

        assertEquals(1, ends.get());
        assertEquals(Collections.singletonList(failure), received);
    }

    @Test
    void aFailedEndStepWithoutAReceiverIsLoggedByClassNameOnly() {
        CommandDispatcher dispatcher = ending(null, (words, status) -> {
            throw new IllegalStateException(SECRET);
        });
        handle(dispatcher, "x");

        List<LogRecord> records = logged(() -> dispatcher.terminate(null, 0));

        assertEquals(1, records.size());
        assertEquals(LOG_TEXT + STATE, records.get(0).getMessage());
        assertNull(records.get(0).getThrown());
        assertNull(records.get(0).getParameters());
    }

    @Test
    void anErrorOfAnEndStepPassesAtOnce() {
        AssertionError error = new AssertionError("end");
        CommandDispatcher dispatcher = ending(null,
                (words, status) -> {
                    throw error;
                },
                (words, status) -> ends.incrementAndGet());
        handle(dispatcher, "x");

        assertSame(error,
                assertThrows(AssertionError.class, () -> dispatcher.terminate(null, 0)));

        assertEquals(0, ends.get());
    }

    @Test
    void anInterruptedEndStepKeepsTheThreadInterrupted() {
        CommandDispatcher dispatcher = ending(received::add, (words, status) -> {
            CommandDispatcherFailureTest.<RuntimeException>sneakyThrow(
                    new InterruptedException());
        });
        handle(dispatcher, "x");

        dispatcher.terminate(null, 0);

        assertTrue(Thread.interrupted());
    }

    private static void assertWraps(Throwable cause, DiwanException thrown) {
        assertEquals(DiwanCoreErrorCode.UNKNOWN, thrown.errorCode());
        assertEquals(Collections.singletonMap("causeType", cause.getClass().getName()),
                thrown.context());
        assertSame(cause, thrown.getCause());
        assertFalse(thrown.getMessage().contains(SECRET), thrown.getMessage());
    }

    private int handle(CommandDispatcher dispatcher, String... words) {
        return dispatcher.handle(Arrays.asList(words), out, err);
    }

    private int call(CommandDispatcher dispatcher, String command) {
        return dispatcher.call(command, Collections.emptyList(), out, err);
    }

    private static DiwanException coded() {
        return new DiwanConsoleCommandFailedException("x", "stopped");
    }

    private static Command command(String name, CommandBody body) {
        return Command.of(CommandSpec.of(name), body);
    }

    private static Command failing(Exception failure) {
        return command("x", run -> {
            throw failure;
        });
    }

    private static Settings depthOf(int limit) {
        return Settings.of(new MapConfigSource(ConfigValues.copyTree(Collections.singletonMap(
                "console", Collections.singletonMap("max_call_depth", limit))), ""));
    }

    private static CommandRegistry registry(Command... commands) {
        return CommandRegistry.of(Arrays.asList(commands), Collections.emptyMap());
    }

    private static CommandDispatcher dispatcher(
            Consumer<Throwable> receiver, Command... commands) {
        return new CommandDispatcher(registry(commands), "x", null, Collections.emptyList(),
                Collections.emptyList(), Collections.emptyList(), receiver, Settings.defaults());
    }

    private CommandDispatcher starting(StartStep step) {
        EndStep end = (words, status) -> ends.incrementAndGet();
        return new CommandDispatcher(registry(command("x", run -> 0)), "x", null,
                Collections.singletonList(step), Collections.singletonList(end),
                Collections.emptyList(), null, Settings.defaults());
    }

    private static CommandDispatcher ending(
            Consumer<Throwable> receiver, EndStep... steps) {
        return new CommandDispatcher(registry(command("x", run -> 0)), "x", null,
                Collections.emptyList(), Arrays.asList(steps), Collections.emptyList(), receiver,
                Settings.defaults());
    }

    private static List<LogRecord> logged(Runnable action) {
        List<LogRecord> records = new ArrayList<>();
        Handler handler = new Handler() {
            @Override
            public void publish(LogRecord record) {
                records.add(record);
            }

            @Override
            public void flush() {
            }

            @Override
            public void close() {
            }
        };
        Logger logger = Logger.getLogger(LOGGER);
        boolean parents = logger.getUseParentHandlers();
        logger.setUseParentHandlers(false);
        logger.addHandler(handler);
        try {
            action.run();
        } finally {
            logger.removeHandler(handler);
            logger.setUseParentHandlers(parents);
        }
        return records;
    }

    @SuppressWarnings("unchecked")
    private static <T extends Throwable> void sneakyThrow(Throwable failure) throws T {
        throw (T) failure;
    }

    /** Keeps the text, counts the flushes and throws when a test asks for it. */
    private static final class ProbeWriter extends Writer {

        private final StringBuilder written = new StringBuilder();
        private RuntimeException onWrite;
        private Throwable onFlush;
        private int flushes;

        @Override
        public void write(char[] text, int offset, int length) {
            if (onWrite != null) {
                throw onWrite;
            }
            written.append(text, offset, length);
        }

        @Override
        public void flush() {
            flushes++;
            if (onFlush != null) {
                CommandDispatcherFailureTest.<RuntimeException>sneakyThrow(onFlush);
            }
        }

        @Override
        public void close() {
        }

        private String text() {
            return written.toString();
        }
    }
}
