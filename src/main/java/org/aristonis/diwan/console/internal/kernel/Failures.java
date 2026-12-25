// --- about start ---
// desc: Reports the failures of a run: the error line, the receiver, the log, the wrapping of
//   foreign exceptions and the flush of both writers.
// outline: Failures, writeLine, report, reportOrLog, toCaller, flush, runWhileErrorPasses
// --- about end ---
package org.aristonis.diwan.console.internal.kernel;

import java.io.PrintWriter;
import java.util.Objects;
import java.util.function.Consumer;
import java.util.logging.Logger;
import java.util.regex.Pattern;
import org.aristonis.diwan.contracts.error.DiwanException;

/**
 * Makes sure no failure of a run is silent, and that reporting one never replaces another.
 *
 * <p>A log record holds a fixed text and a class name, because a message can hold words that were
 * typed. Nothing is added to a failure as suppressed, because one failure object can reach many
 * callers.
 *
 * <p>The object is immutable and safe to share between threads when the receiver is.
 */
final class Failures {

    // The module name, so that an application can configure the log without an internal name.
    private static final Logger LOG = Logger.getLogger("org.aristonis.diwan.console");
    private static final String LOG_TEXT =
            "A console run had a failure that was not handed over: ";
    // A message must stay one line and must not steer a terminal.
    private static final Pattern NOT_PRINTED =
            Pattern.compile("\\r\\n|[\\p{Cc}\\u2028\\u2029]");

    private final Consumer<? super Throwable> receiver;

    /**
     * Creates the reporter of one kernel.
     *
     * @param receiver the receiver of causes, or {@code null} for none
     */
    Failures(Consumer<? super Throwable> receiver) {
        this.receiver = receiver;
    }

    /**
     * Writes the one line of a failure. It does not hand the failure to the receiver; that is
     * {@link #report(Exception)}. A {@link RuntimeException} of the writer is a second failure:
     * it goes to the receiver or the log. Without a receiver the failure that got no line is
     * logged too, also when the writer only sets its error flag.
     *
     * @param failure the failure
     * @param errors the writer of errors
     * @throws NullPointerException if an argument is {@code null}
     */
    void writeLine(Exception failure, PrintWriter errors) {
        Objects.requireNonNull(failure, "failure");
        Objects.requireNonNull(errors, "errors");
        try {
            errors.println(lineOf(failure));
            // A PrintWriter throws nothing when it is closed or its target fails; only its
            // error flag shows that the line may be lost.
            if (receiver == null && errors.checkError()) {
                log(failure);
            }
        } catch (RuntimeException writing) {
            // With a receiver, the caller's report hands the failure over, so only the log
            // needs it here.
            if (receiver == null) {
                log(failure);
            }
            reportOrLog(writing);
        }
    }

    /**
     * Hands a failure of a run to the receiver. Without a receiver nothing happens, because the
     * failure has its line or goes to the caller.
     *
     * @param failure the failure
     * @throws NullPointerException if {@code failure} is {@code null}
     */
    void report(Exception failure) {
        Objects.requireNonNull(failure, "failure");
        if (receiver != null) {
            handOver(failure);
        }
    }

    private boolean handOver(Exception failure) {
        try {
            receiver.accept(failure);
            return true;
        } catch (Exception thrown) {
            // A receiver can throw a checked exception without declaring it.
            if (thrown instanceof InterruptedException) {
                Thread.currentThread().interrupt();
            }
            log(thrown);
            return false;
        }
    }

    /**
     * Hands a failure that has no other trace to the receiver, or logs it when there is none
     * or when the receiver throws.
     * This is for a failed end step and for a second failure.
     *
     * @param failure the failure
     * @throws NullPointerException if {@code failure} is {@code null}
     */
    void reportOrLog(Exception failure) {
        Objects.requireNonNull(failure, "failure");
        if (receiver == null || !handOver(failure)) {
            log(failure);
        }
    }

    /**
     * Turns a failure into what a caller from code gets.
     *
     * @param failure the failure
     * @return the same object for a {@link DiwanException}, otherwise a new wrapper
     * @throws NullPointerException if {@code failure} is {@code null}
     * @throws Error the failure itself when it is an {@code Error}
     */
    static DiwanException toCaller(Throwable failure) {
        Objects.requireNonNull(failure, "failure");
        if (failure instanceof Error error) {
            throw error;
        }
        if (failure instanceof DiwanException coded) {
            return coded;
        }
        return new DiwanConsoleUnexpectedFailureException(failure);
    }

    /**
     * Flushes both writers, also when the first one fails. When both fail, the failure of
     * {@code errors} is a second failure and goes to the receiver or the log.
     *
     * @param output the writer of the result
     * @param errors the writer of errors
     * @return the first exception of a flush, or {@code null} when both succeeded
     * @throws NullPointerException if a writer is {@code null}
     * @throws Error if a flush throws it, after the other writer was flushed
     */
    Exception flush(PrintWriter output, PrintWriter errors) {
        Objects.requireNonNull(output, "output");
        Objects.requireNonNull(errors, "errors");
        Exception first;
        try {
            first = flushFailureOf(output);
        } catch (Error passing) {
            runWhileErrorPasses(() -> {
                Exception other = flushFailureOf(errors);
                if (other != null) {
                    reportOrLog(other);
                }
            });
            throw passing;
        }
        Exception second;
        try {
            second = flushFailureOf(errors);
        } catch (Error passing) {
            if (first != null) {
                runWhileErrorPasses(() -> reportOrLog(first));
            }
            throw passing;
        }
        if (first == null) {
            return second;
        }
        if (second != null) {
            reportOrLog(second);
        }
        return first;
    }

    /**
     * Runs a step of the clean-up while an {@code Error} is on its way, and drops an {@code Error}
     * of the step, so that the first one reaches the caller.
     *
     * @param step the step
     */
    static void runWhileErrorPasses(Runnable step) {
        try {
            step.run();
        } catch (Error second) {
            // Dropped: the caller throws the first Error, which must not be replaced.
        }
    }

    private static Exception flushFailureOf(PrintWriter writer) {
        try {
            writer.flush();
            return null;
        } catch (Exception failure) {
            return failure;
        }
    }

    private static String lineOf(Exception failure) {
        if (failure instanceof DiwanException
                && !(failure instanceof DiwanConsoleUnexpectedFailureException)) {
            return NOT_PRINTED.matcher(String.valueOf(failure.getMessage())).replaceAll(" ");
        }
        return classNameOf(failure);
    }

    // The wrapper stands for its cause, so the cause is the class that tells something.
    private static String classNameOf(Exception failure) {
        Throwable named = failure instanceof DiwanConsoleUnexpectedFailureException
                ? failure.getCause()
                : failure;
        return named.getClass().getName();
    }

    private static void log(Exception failure) {
        LOG.warning(LOG_TEXT + classNameOf(failure));
    }
}
