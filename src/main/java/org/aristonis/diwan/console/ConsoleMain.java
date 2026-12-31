// --- about start ---
// desc: The one line in main: runs the command line at a terminal, runs the end steps, stops
//   cleanly on Ctrl+C and ends the process with the status.
// outline: ConsoleMain (exit, run, requireAll, runEach, runAfterFailure)
// --- about end ---
package org.aristonis.diwan.console;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Objects;
import org.aristonis.diwan.console.internal.stop.RunStop;
import org.aristonis.diwan.console.internal.stop.StopHook;
import org.aristonis.diwan.console.internal.tty.JdkConsole;
import org.aristonis.diwan.console.terminal.Terminal;

/**
 * The entry of a command-line program: one line in {@code main} runs the command named on the
 * command line, then the end steps, then ends the process.
 *
 * <pre>{@code
 * public static void main(String[] args) {
 *     CommandKernel kernel = CommandKernel.builder("shop", "2.4.0")
 *             .add(prune, clear)
 *             .build();
 *     ConsoleMain.exit(kernel, args);
 * }
 * }</pre>
 *
 * <p>The process ends with the status that {@link CommandKernel#handle} gives: the status of the
 * command, or 1 for a failure. The end steps get the same status.
 *
 * <p>An {@code Error}, or a failure of the terminal, does not leave {@code main}. The uncaught
 * exception handler of the calling thread gets the failure, which by default prints it as the JVM
 * does, and the process ends with 1, also while threads of the application still run. The end
 * steps get 1 when the start steps had succeeded. A terminal that fails to give its writers or its
 * colour answers fails before the start steps, so no step runs.
 *
 * <h2>Ctrl+C and kill</h2>
 *
 * <p>Both request a stop. The process then ends with 130 after Ctrl+C and 143 after kill, and the
 * other shutdown hooks of the application still run. What happens to the command depends on
 * whether it uses one of {@link CommandRun#isStopRequested()}, {@link CommandRun#awaitStop} or
 * {@link CommandRun#onStop}:
 *
 * <ul>
 *   <li>A command that uses one of them gets time to end, together with its cleanups and the end
 *       steps, but never longer than {@link CommandKernel#stopTimeout()} seconds. A limit of 0
 *       means no wait.
 *   <li>A command that uses none of them is ended at once, and the end steps do not run.
 * </ul>
 *
 * <p>A {@linkplain AroundStep hook around commands} that uses one of them counts as such a use for
 * each command it encloses.
 *
 * <p>Ctrl+C waits only from the first use of one of these methods on, so a command that takes
 * part calls one before its first piece of work. Only the command started here and those it runs
 * with {@link CommandRun#call} are waited for, not one it reaches through the kernel itself.
 *
 * <p>While a question waits for its answer, only the cleanups are waited for: the read cannot be
 * woken, and the end steps do not run. A stop that comes while the end steps run waits for them,
 * up to the same limit.
 *
 * <p>A command never calls {@code System.exit}. When it does, the process ends with the status
 * given there, and neither a cleanup nor an end step runs. An exit from another thread than the
 * one of the command counts as a stop request. Never call this class from a shutdown hook: it ends
 * the process, and that waits for the hook.
 *
 * <p>{@code kill -9} and a crash of the JVM run nothing.
 *
 * <h2>JDK 22 to 24</h2>
 *
 * <p>These versions give a console without a terminal unless the system property
 * {@code jdk.console} is {@code java.base}. This class sets it when it is not set. An application
 * that uses {@link System#console()} before it calls this class starts the JVM with
 * {@code -Djdk.console=java.base}.
 */
public final class ConsoleMain {

    private static final int FAILURE_STATUS = 1;

    /** Not instantiated: the class holds static methods only. */
    private ConsoleMain() {
    }

    /**
     * Runs the command line at the terminal of the process, {@link Terminal#system()}, and ends
     * the process. It never returns, and throws only to refuse {@code null}.
     *
     * @param kernel the kernel of the application
     * @param arguments the words of the command line, as {@code main} gets them; copied
     * @throws NullPointerException if an argument or a word is {@code null}; nothing ran
     */
    public static void exit(CommandKernel kernel, String[] arguments) {
        // Before the terminal is asked for: the property counts only until the first use.
        JdkConsole.prepare();
        exit(kernel, arguments, Terminal.system());
    }

    /**
     * Runs the command line at a terminal of the caller, and ends the process, as
     * {@link #exit(CommandKernel, String[])} does.
     *
     * @param kernel the kernel of the application
     * @param arguments the words of the command line, as {@code main} gets them; copied
     * @param terminal the terminal of the run
     * @throws NullPointerException if an argument or a word is {@code null}; nothing ran
     */
    public static void exit(CommandKernel kernel, String[] arguments, Terminal terminal) {
        JdkConsole.prepare();
        List<String> words = Arrays.asList(Objects.requireNonNull(arguments, "arguments"));
        requireAll(kernel, words, terminal);
        int status = FAILURE_STATUS;
        try {
            status = run(kernel, words, terminal);
        } catch (Throwable failure) {
            // Not thrown on: main would die, and a thread of the application that is not a
            // daemon would then keep the process alive for ever.
            Thread current = Thread.currentThread();
            current.getUncaughtExceptionHandler().uncaughtException(current, failure);
        } finally {
            // Also when the handler itself throws.
            System.exit(status);
        }
    }

    // All of exit but the end of the process.
    static int run(CommandKernel kernel, List<String> words, Terminal terminal) {
        requireAll(kernel, words, terminal);
        List<String> copy = Collections.unmodifiableList(new ArrayList<>(words));
        RunStop stop = kernel.newRunStop();
        StopHook hook = new StopHook(
                Thread.currentThread(), kernel.stop(), stop, kernel::stopTimeout);
        // The JVM is ending already: with no hook to hold it, a command would be cut midway.
        if (!hook.add()) {
            kernel.release(stop);
            return FAILURE_STATUS;
        }
        int[] status = {FAILURE_STATUS};
        runEach(
                () -> status[0] = kernel.handleStoppable(copy, terminal, stop),
                stop::endStepsStarted,
                () -> kernel.terminate(copy, status[0]),
                // The run flushed before the end steps, which can write to the terminal too.
                () -> flush(terminal),
                stop::done,
                hook::remove,
                () -> kernel.release(stop));
        return status[0];
    }

    private static void flush(Terminal terminal) {
        terminal.output().flush();
        terminal.errors().flush();
    }

    private static void requireAll(
            CommandKernel kernel, List<String> words, Terminal terminal) {
        Objects.requireNonNull(kernel, "kernel");
        for (String word : Objects.requireNonNull(words, "arguments")) {
            Objects.requireNonNull(word, "arguments");
        }
        Objects.requireNonNull(terminal, "terminal");
    }

    // As one finally for each later step, except that a later failure never replaces the first.
    private static void runEach(Runnable... steps) {
        for (int index = 0; index < steps.length; index++) {
            boolean isCompleted = false;
            try {
                steps[index].run();
                isCompleted = true;
            } finally {
                if (!isCompleted) {
                    runAfterFailure(steps, index + 1);
                }
            }
        }
    }

    private static void runAfterFailure(Runnable[] steps, int from) {
        for (int index = from; index < steps.length; index++) {
            try {
                steps[index].run();
            } catch (Throwable dropped) {
                // Dropped: the first failure is on its way. It is not added as suppressed,
                // because that throws when both are one object.
            }
        }
    }
}
