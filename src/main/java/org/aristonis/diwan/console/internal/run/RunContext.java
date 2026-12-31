// --- about start ---
// desc: One level of a run: its frame as the command sees it, its cleanups and the way to call.
// outline: RunContext (Caller, output, errors, level, call, isColorOutput, isColorErrors, stop,
//   onStop, asker, close)
// --- about end ---
package org.aristonis.diwan.console.internal.run;

import java.io.PrintWriter;
import java.util.List;
import java.util.Objects;
import org.aristonis.diwan.console.Verbosity;
import org.aristonis.diwan.console.internal.ask.Asker;
import org.aristonis.diwan.console.internal.stop.RunStop;

/**
 * What one level of a run sees of its {@link RunFrame}, with the cleanups it registered and the
 * way to call another command. A called command gets a context of its own.
 *
 * <p>Thread safety: safe to share. The writers are those of the caller, so their own rules
 * apply.
 */
public final class RunContext {

    private final RunFrame frame;
    // The output as the command sees it: the discarding writer when the level is quiet.
    private final PrintWriter shown;
    private final Caller caller;
    private final RunStop.Scope scope;

    /**
     * Creates the context of one level. Neither writer is closed by this class.
     *
     * @param frame what the run carries
     * @param caller the code that runs a command called from this run
     * @throws NullPointerException if an argument is {@code null}
     */
    public RunContext(RunFrame frame, Caller caller) {
        this.frame = Objects.requireNonNull(frame, "frame");
        this.caller = Objects.requireNonNull(caller, "caller");
        this.shown = isQuiet() ? DiscardWriter.printWriter() : frame.output();
        this.scope = frame.stop().newScope();
    }

    /**
     * Returns the writer for the result of the command.
     *
     * @return the writer of the caller, or a writer of this context that drops the text when
     *     the level is {@link Verbosity#QUIET}
     */
    public PrintWriter output() {
        return shown;
    }

    /**
     * Returns the writer for warnings and errors.
     *
     * @return the writer of the caller, at every level
     */
    public PrintWriter errors() {
        return frame.errors();
    }

    /**
     * Returns the level of this run.
     *
     * @return the level
     */
    public Verbosity level() {
        return frame.level();
    }

    /**
     * Tells whether the output writer takes colour.
     *
     * @return {@code true} for colour
     */
    public boolean isColorOutput() {
        return frame.isColorOutput();
    }

    /**
     * Tells whether the error writer takes colour.
     *
     * @return {@code true} for colour
     */
    public boolean isColorErrors() {
        return frame.isColorErrors();
    }

    /**
     * Returns the stop of the outermost run.
     *
     * @return the stop
     */
    public RunStop stop() {
        return frame.stop();
    }

    /**
     * Registers code that runs when a stop is requested. It stays registered until it is taken
     * back or this context is closed. When the stop is requested already, it runs at once on
     * this thread.
     *
     * @param cleanup the code
     * @return the code that takes this registration back, never {@code null}
     * @throws NullPointerException if {@code cleanup} is {@code null}
     * @throws Error the {@code Error} of a cleanup that runs at once
     */
    public Runnable onStop(Runnable cleanup) {
        return scope.add(cleanup);
    }

    /**
     * Returns the one who asks the questions of this run. It gets the two writers of the frame
     * to flush them before a question, also when this run is quiet.
     *
     * @param command the name of the command that asks
     * @return a new asker
     * @throws NullPointerException if {@code command} is {@code null}
     */
    public Asker asker(String command) {
        return new Asker(command, frame.dialog(), isQuiet(), frame.stop(), frame.output(),
                frame.errors());
    }

    /**
     * Runs another command with the frame of this run.
     *
     * @param command the name of the command
     * @param arguments the words after the name, handed on as given
     * @param silent whether that command gets the {@linkplain RunFrame#silenced() silenced}
     *     frame; otherwise it gets the frame of this run, with the writers of the caller also
     *     when this run is quiet
     * @return the status that the {@link Caller} returns
     * @throws NullPointerException if {@code command}, {@code arguments} or one of its words is
     *     {@code null}
     * @throws org.aristonis.diwan.contracts.error.DiwanException if that command cannot be run
     *     or fails
     * @throws Error the {@code Error} of that command or of a writer
     */
    public int call(String command, List<String> arguments, boolean silent) {
        return caller.call(command, arguments, silent ? frame.silenced() : frame);
    }

    /**
     * Ends this level: its cleanups that have not run are dropped, or run now when the stop is
     * requested.
     *
     * @throws Error the {@code Error} of a cleanup that runs now
     */
    public void close() {
        scope.close();
    }

    private boolean isQuiet() {
        return frame.level() == Verbosity.QUIET;
    }

    /** Runs a command that another command calls. */
    public interface Caller {

        /**
         * Runs one command.
         *
         * @param command the name of the command
         * @param arguments the words after the name
         * @param frame what the run of the command carries, before its own words are read
         * @return the status of the command
         * @throws NullPointerException if {@code command}, {@code arguments} or one of its words,
         *     or {@code frame}, is {@code null}
         * @throws org.aristonis.diwan.contracts.error.DiwanException if the command cannot be run
         *     or fails
         * @throws Error the {@code Error} of the command or of a writer
         */
        int call(String command, List<String> arguments, RunFrame frame);
    }
}
