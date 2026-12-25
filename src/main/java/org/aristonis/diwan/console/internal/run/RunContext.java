// --- about start ---
// desc: What a run carries besides its words: the two writers, the level and the way to call.
// outline: RunContext (Caller, output, errors, level, call)
// --- about end ---
package org.aristonis.diwan.console.internal.run;

import java.io.PrintWriter;
import java.util.List;
import java.util.Objects;
import org.aristonis.diwan.console.Verbosity;

/**
 * The writers, the level and the way to call another command, for one run.
 *
 * <p>Thread safety: immutable. The writers are those of the caller, so their own rules apply.
 */
public final class RunContext {

    private final PrintWriter output;
    // The output as the command sees it: the discarding writer when the level is quiet.
    private final PrintWriter shown;
    private final PrintWriter errors;
    private final Verbosity level;
    private final Caller caller;

    /**
     * Creates the context of one run. Neither writer is flushed or closed by this class.
     *
     * @param output the writer of the caller for the result
     * @param errors the writer of the caller for warnings and errors, may be {@code output}
     * @param level the level of this run
     * @param caller the code that runs a command called from this run
     * @throws NullPointerException if an argument is {@code null}
     */
    public RunContext(PrintWriter output, PrintWriter errors, Verbosity level, Caller caller) {
        this.output = Objects.requireNonNull(output, "output");
        this.errors = Objects.requireNonNull(errors, "errors");
        this.level = Objects.requireNonNull(level, "level");
        this.caller = Objects.requireNonNull(caller, "caller");
        this.shown = level == Verbosity.QUIET ? DiscardWriter.printWriter() : output;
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
        return errors;
    }

    /**
     * Returns the level of this run.
     *
     * @return the level
     */
    public Verbosity level() {
        return level;
    }

    /**
     * Runs another command at the level of this run.
     *
     * @param command the name of the command
     * @param arguments the words after the name, handed on as given
     * @param silent whether both texts of that command are dropped; otherwise it gets the two
     *     writers of the caller, also when this run is quiet
     * @return the status that the {@link Caller} returns
     * @throws NullPointerException if {@code command}, {@code arguments} or one of its words is
     *     {@code null}
     * @throws org.aristonis.diwan.contracts.error.DiwanException if that command cannot be run
     *     or fails
     * @throws Error the {@code Error} of that command or of a writer
     */
    public int call(String command, List<String> arguments, boolean silent) {
        if (silent) {
            return caller.call(command, arguments,
                    DiscardWriter.printWriter(), DiscardWriter.printWriter(), level);
        }
        return caller.call(command, arguments, output, errors, level);
    }

    /** Runs a command that another command calls. */
    public interface Caller {

        /**
         * Runs one command.
         *
         * @param command the name of the command
         * @param arguments the words after the name
         * @param output the writer for the result
         * @param errors the writer for warnings and errors
         * @param level the level of the calling run
         * @return the status of the command
         * @throws NullPointerException if {@code command}, {@code arguments} or one of its words,
         *     or a writer, is {@code null}
         * @throws org.aristonis.diwan.contracts.error.DiwanException if the command cannot be run
         *     or fails
         * @throws Error the {@code Error} of the command or of a writer
         */
        int call(String command, List<String> arguments, PrintWriter output, PrintWriter errors,
                Verbosity level);
    }
}
