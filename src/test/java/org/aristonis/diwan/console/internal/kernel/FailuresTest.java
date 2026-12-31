// --- about start ---
// desc: Tests the error line, the receiver, the log, the wrapper and the flush of a run.
// outline: FailuresTest, ThrowingWriter, logged, assertLogged, closed, lineOf, sneakyThrow
// --- about end ---
package org.aristonis.diwan.console.internal.kernel;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.PrintWriter;
import java.io.StringWriter;
import java.io.Writer;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.logging.Handler;
import java.util.logging.Level;
import java.util.logging.LogRecord;
import java.util.logging.Logger;
import org.aristonis.diwan.console.exception.DiwanConsoleCommandFailedException;
import org.aristonis.diwan.contracts.error.DiwanCoreErrorCode;
import org.aristonis.diwan.contracts.error.DiwanException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.parallel.ResourceLock;

@ResourceLock("org.aristonis.diwan.console.logging")
class FailuresTest {

    private static final String SECRET = "zqxsecret";
    private static final String LOGGER = "org.aristonis.diwan.console";
    private static final String LOG_TEXT =
            "A console run had a failure that was not handed over: ";
    private static final String STATE = "java.lang.IllegalStateException";
    private static final String ARGUMENT = "java.lang.IllegalArgumentException";
    private static final String UNSUPPORTED = "java.lang.UnsupportedOperationException";

    private final List<Throwable> received = new ArrayList<>();
    private final Failures withReceiver = new Failures(received::add);
    private final Failures withoutReceiver = new Failures(null);

    @Test
    void theWrapperHoldsTheClassNameOfItsCauseAndNoText() {
        IllegalStateException cause = new IllegalStateException(SECRET);

        DiwanException wrapper = Failures.toCaller(cause);

        assertEquals(DiwanCoreErrorCode.UNKNOWN, wrapper.errorCode());
        assertEquals(Collections.singletonMap("causeType", STATE), wrapper.context());
        assertSame(cause, wrapper.getCause());
        assertFalse(wrapper.getMessage().contains(SECRET), wrapper.getMessage());
        assertFalse(wrapper.context().toString().contains(SECRET));
        assertEquals(0, wrapper.getSuppressed().length);
    }

    @Test
    void eachCallerOfAForeignExceptionGetsItsOwnWrapper() {
        Exception cause = new Exception(SECRET);

        assertNotSame(Failures.toCaller(cause), Failures.toCaller(cause));
    }

    @Test
    void aCodedErrorReachesTheCallerUnchanged() {
        DiwanException coded = new DiwanConsoleCommandFailedException("x", "stopped");

        assertSame(coded, Failures.toCaller(coded));
    }

    @Test
    void anErrorPassesToTheCaller() {
        AssertionError error = new AssertionError();

        assertSame(error, assertThrows(AssertionError.class, () -> Failures.toCaller(error)));
    }

    @Test
    void theLineOfACodedErrorIsItsMessage() {
        DiwanException coded = new DiwanConsoleCommandFailedException("x", "stopped");

        assertEquals(coded.getMessage() + System.lineSeparator(), lineOf(coded));
    }

    @Test
    void theLineOfAWrapperIsTheClassNameOfItsCause() {
        Exception wrapper = Failures.toCaller(new IllegalStateException(SECRET));

        assertEquals(STATE + System.lineSeparator(), lineOf(wrapper));
    }

    @Test
    void theLineOfAForeignExceptionIsItsClassNameOnly() {
        assertEquals(
                STATE + System.lineSeparator(), lineOf(new IllegalStateException(SECRET)));
    }

    @Test
    void eachLineBreakOfAMessageBecomesOneSpace() {
        DiwanException coded =
                new DiwanConsoleCommandFailedException("x", "a\r\nb\rc\nd\n\ne");

        String line = lineOf(coded);

        assertTrue(line.endsWith(": a b c d  e" + System.lineSeparator()), line);
    }

    @Test
    void aWriterThatThrowsGivesItsFailureToTheReceiver() {
        IllegalArgumentException broken = new IllegalArgumentException(SECRET);
        PrintWriter errors = new PrintWriter(new ThrowingWriter(broken, null));
        Exception failure = new IllegalStateException();

        List<LogRecord> records = logged(() -> withReceiver.writeLine(failure, errors));

        assertEquals(Arrays.asList(broken), received);
        assertTrue(records.isEmpty());
        assertEquals(0, failure.getSuppressed().length);
    }

    @Test
    void aWriterThatThrowsWithoutAReceiverLogsBothFailures() {
        PrintWriter errors = new PrintWriter(
                new ThrowingWriter(new IllegalArgumentException(SECRET), null));

        List<LogRecord> records = logged(
                () -> withoutReceiver.writeLine(new IllegalStateException(SECRET), errors));

        assertLogged(records, STATE, ARGUMENT);
    }

    @Test
    void aLineThatAClosedWriterLosesIsLoggedWithoutAReceiver() {
        PrintWriter errors = closed();

        List<LogRecord> records = logged(() ->
                withoutReceiver.writeLine(new IllegalStateException(SECRET), errors));

        assertLogged(records, STATE);
    }

    @Test
    void aLineThatAClosedWriterLosesIsNotLoggedWithAReceiver() {
        PrintWriter errors = closed();

        List<LogRecord> records = logged(
                () -> withReceiver.writeLine(new IllegalStateException(), errors));

        assertTrue(records.isEmpty());
        assertTrue(received.isEmpty());
    }

    @Test
    void eachControlCharacterAndSeparatorOfAMessageBecomesOneSpace() {
        char[] unprinted = {0, '\t', 0x0b, '\f', 0x1b, 0x7f, 0x85, 0x9b, 0x2028, 0x2029};
        StringBuilder message = new StringBuilder("a");
        for (char one : unprinted) {
            message.append(one).append('b');
        }
        DiwanException coded =
                new DiwanConsoleCommandFailedException("x", message.toString());

        String line = lineOf(coded);

        assertTrue(line.endsWith(
                ": a" + " b".repeat(unprinted.length) + System.lineSeparator()), line);
    }

    @Test
    void theFirstErrorOfTwoFlushesPasses() {
        AssertionError first = new AssertionError("output");
        PrintWriter output = new PrintWriter(new ThrowingWriter(null, first));
        PrintWriter errors =
                new PrintWriter(new ThrowingWriter(null, new AssertionError("errors")));

        assertSame(first, assertThrows(
                AssertionError.class, () -> withReceiver.flush(output, errors)));
    }

    @Test
    void anErrorOfTheReceiverDoesNotReplaceAnErrorOfAFlush() {
        Failures failures = new Failures(cause -> {
            throw new AssertionError("receiver");
        });
        AssertionError passing = new AssertionError("flush");
        PrintWriter failing =
                new PrintWriter(new ThrowingWriter(null, new IllegalStateException()));
        PrintWriter fatal = new PrintWriter(new ThrowingWriter(null, passing));

        assertSame(passing, assertThrows(
                AssertionError.class, () -> failures.flush(fatal, failing)));
        assertSame(passing, assertThrows(
                AssertionError.class, () -> failures.flush(failing, fatal)));
    }

    @Test
    void aReportedFailureReachesTheReceiver() {
        Exception failure = new IllegalStateException();
        Exception endStep = new IllegalArgumentException();

        List<LogRecord> records = logged(() -> {
            withReceiver.report(failure);
            withReceiver.reportOrLog(endStep);
        });

        assertEquals(Arrays.asList(failure, endStep), received);
        assertTrue(records.isEmpty());
    }

    @Test
    void aReportWithoutAReceiverLogsNothing() {
        assertTrue(logged(() -> withoutReceiver.report(new IllegalStateException())).isEmpty());
    }

    @Test
    void aFailedEndStepWithoutAReceiverIsLoggedByClassName() {
        List<LogRecord> records = logged(
                () -> withoutReceiver.reportOrLog(new IllegalStateException(SECRET)));

        assertLogged(records, STATE);
    }

    @Test
    void theLogNamesTheCauseOfAWrapper() {
        Exception wrapper = Failures.toCaller(new IllegalStateException(SECRET));

        assertLogged(logged(() -> withoutReceiver.reportOrLog(wrapper)), STATE);
    }

    @Test
    void anExceptionOfTheReceiverIsLoggedAndDoesNotEscape() {
        Failures failures = new Failures(cause -> {
            throw new UnsupportedOperationException(SECRET);
        });

        List<LogRecord> records = logged(() -> failures.report(new IllegalStateException()));

        assertLogged(records, UNSUPPORTED);
    }

    @Test
    void aFailureThatTheReceiverDidNotTakeIsLoggedToo() {
        Failures failures = new Failures(failure -> {
            throw new IllegalArgumentException(SECRET);
        });

        List<LogRecord> records = logged(
                () -> failures.reportOrLog(new IllegalStateException(SECRET)));

        assertLogged(records, ARGUMENT, STATE);
    }

    @Test
    void anInterruptOfTheReceiverKeepsTheThreadInterrupted() {
        Failures failures = new Failures(
                cause -> FailuresTest.<RuntimeException>sneakyThrow(new InterruptedException()));

        List<LogRecord> records = logged(() -> failures.report(new IllegalStateException()));

        assertTrue(Thread.interrupted());
        assertLogged(records, "java.lang.InterruptedException");
    }

    @Test
    void anErrorOfTheReceiverPasses() {
        AssertionError error = new AssertionError();
        Failures failures = new Failures(cause -> {
            throw error;
        });

        assertSame(error, assertThrows(
                AssertionError.class, () -> failures.report(new IllegalStateException())));
    }

    @Test
    void bothWritersAreFlushedWhenNothingFails() {
        ThrowingWriter output = new ThrowingWriter(null, null);
        ThrowingWriter errors = new ThrowingWriter(null, null);

        Exception failure =
                withReceiver.flush(new PrintWriter(output), new PrintWriter(errors));

        assertNull(failure);
        assertEquals(1, output.flushes);
        assertEquals(1, errors.flushes);
    }

    @Test
    void aFailedFlushOfTheOutputStillFlushesTheErrors() {
        IllegalStateException broken = new IllegalStateException();
        ThrowingWriter errors = new ThrowingWriter(null, null);

        Exception failure = withReceiver.flush(
                new PrintWriter(new ThrowingWriter(null, broken)), new PrintWriter(errors));

        assertSame(broken, failure);
        assertEquals(1, errors.flushes);
        assertTrue(received.isEmpty());
    }

    @Test
    void aFailedFlushOfTheErrorsIsReturned() {
        IllegalStateException broken = new IllegalStateException();

        Exception failure = withReceiver.flush(
                new PrintWriter(new StringWriter()),
                new PrintWriter(new ThrowingWriter(null, broken)));

        assertSame(broken, failure);
        assertTrue(received.isEmpty());
    }

    @Test
    void theSecondFailedFlushGoesToTheReceiver() {
        IllegalStateException first = new IllegalStateException();
        IllegalArgumentException second = new IllegalArgumentException();

        Exception failure = withReceiver.flush(
                new PrintWriter(new ThrowingWriter(null, first)),
                new PrintWriter(new ThrowingWriter(null, second)));

        assertSame(first, failure);
        assertArrayEquals(new Throwable[0], first.getSuppressed());
        assertEquals(Arrays.asList(second), received);
    }

    @Test
    void theSecondFailedFlushWithoutAReceiverIsLogged() {
        PrintWriter output =
                new PrintWriter(new ThrowingWriter(null, new IllegalStateException(SECRET)));
        PrintWriter errors =
                new PrintWriter(new ThrowingWriter(null, new IllegalArgumentException(SECRET)));

        List<LogRecord> records = logged(() -> withoutReceiver.flush(output, errors));

        assertLogged(records, ARGUMENT);
    }

    @Test
    void anErrorOfTheOutputPassesAfterTheErrorsWereFlushed() {
        AssertionError error = new AssertionError();
        IllegalStateException broken = new IllegalStateException();
        PrintWriter output = new PrintWriter(new ThrowingWriter(null, error));
        ThrowingWriter errors = new ThrowingWriter(null, broken);

        AssertionError passed = assertThrows(
                AssertionError.class,
                () -> withReceiver.flush(output, new PrintWriter(errors)));

        assertSame(error, passed);
        assertEquals(1, errors.flushes);
        assertEquals(Arrays.asList(broken), received);
    }

    @Test
    void anErrorOfTheErrorsPassesAndTheOutputFailureIsKept() {
        AssertionError error = new AssertionError();
        IllegalStateException broken = new IllegalStateException();
        PrintWriter output = new PrintWriter(new ThrowingWriter(null, broken));
        PrintWriter errors = new PrintWriter(new ThrowingWriter(null, error));

        assertSame(error, assertThrows(
                AssertionError.class, () -> withReceiver.flush(output, errors)));
        assertEquals(Arrays.asList(broken), received);
    }

    private static PrintWriter closed() {
        PrintWriter writer = new PrintWriter(new StringWriter());
        writer.close();
        return writer;
    }

    private String lineOf(Exception failure) {
        StringWriter text = new StringWriter();
        PrintWriter errors = new PrintWriter(text);
        withReceiver.writeLine(failure, errors);
        errors.flush();
        return text.toString();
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

    private static void assertLogged(List<LogRecord> records, String... classNames) {
        List<String> messages = new ArrayList<>();
        List<String> expected = new ArrayList<>();
        for (String className : classNames) {
            expected.add(LOG_TEXT + className);
        }
        for (LogRecord record : records) {
            assertEquals(LOGGER, record.getLoggerName());
            assertEquals(Level.WARNING, record.getLevel());
            assertNull(record.getThrown());
            assertNull(record.getParameters());
            messages.add(record.getMessage());
        }
        assertEquals(expected, messages);
    }

    @SuppressWarnings("unchecked")
    private static <T extends Throwable> void sneakyThrow(Throwable failure) throws T {
        throw (T) failure;
    }

    private static final class ThrowingWriter extends Writer {

        private final RuntimeException onWrite;
        private final Throwable onFlush;
        private int flushes;

        private ThrowingWriter(RuntimeException onWrite, Throwable onFlush) {
            this.onWrite = onWrite;
            this.onFlush = onFlush;
        }

        @Override
        public void write(char[] text, int offset, int length) {
            if (onWrite != null) {
                throw onWrite;
            }
        }

        @Override
        public void flush() {
            flushes++;
            if (onFlush != null) {
                FailuresTest.<RuntimeException>sneakyThrow(onFlush);
            }
        }

        @Override
        public void close() {
        }
    }
}
