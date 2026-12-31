// --- about start ---
// desc: What one run carries besides its words: writers, level, asking, stop and colour.
// outline: RunFrame, plain, atTerminal, at, withoutAsking, silenced, output, errors, level,
//   dialog, stop, isColorOutput, isColorErrors
// --- about end ---
package org.aristonis.diwan.console.internal.run;

import java.io.PrintWriter;
import java.util.Objects;
import java.util.function.IntSupplier;
import org.aristonis.diwan.console.Verbosity;
import org.aristonis.diwan.console.internal.ask.Dialog;
import org.aristonis.diwan.console.internal.stop.RunStop;
import org.aristonis.diwan.console.terminal.Terminal;

/**
 * What one run carries besides its words. A nested run gets this frame or a changed copy of it.
 *
 * <p>Thread safety: immutable. The writers are those of the caller, so their own rules apply.
 */
public final class RunFrame {

    private final PrintWriter output;
    private final PrintWriter errors;
    private final Verbosity level;
    private final Dialog dialog;
    private final RunStop stop;
    private final boolean colorOutput;
    private final boolean colorErrors;

    private RunFrame(PrintWriter output, PrintWriter errors, Verbosity level, Dialog dialog,
            RunStop stop, boolean colorOutput, boolean colorErrors) {
        this.output = Objects.requireNonNull(output, "output");
        this.errors = Objects.requireNonNull(errors, "errors");
        this.level = Objects.requireNonNull(level, "level");
        this.dialog = dialog;
        this.stop = Objects.requireNonNull(stop, "stop");
        this.colorOutput = colorOutput;
        this.colorErrors = colorErrors;
    }

    /**
     * Returns the frame of a run without a terminal: no colour, and nobody is asked.
     *
     * @param output the writer of the caller for the result
     * @param errors the writer of the caller for warnings and errors, may be {@code output}
     * @param level the level of the run
     * @param stop the stop of the outermost run
     * @return the frame
     * @throws NullPointerException if an argument is {@code null}
     */
    public static RunFrame plain(PrintWriter output, PrintWriter errors, Verbosity level,
            RunStop stop) {
        return new RunFrame(output, errors, level, Dialog.none(), stop, false, false);
    }

    /**
     * Returns the frame of a run at a terminal, at the normal level. The writers and the colour
     * are passed beside the terminal, so that the caller reads them from it only once.
     *
     * @param terminal the terminal that is asked
     * @param output the output writer of the terminal
     * @param errors the error writer of the terminal
     * @param colorOutput whether {@code output} takes colour
     * @param colorErrors whether {@code errors} takes colour
     * @param tries gives the most tries of one question
     * @param stop the stop of the outermost run
     * @return the frame
     * @throws NullPointerException if an argument is {@code null}
     */
    public static RunFrame atTerminal(Terminal terminal, PrintWriter output, PrintWriter errors,
            boolean colorOutput, boolean colorErrors, IntSupplier tries, RunStop stop) {
        return new RunFrame(output, errors, Verbosity.NORMAL, Dialog.of(terminal, tries), stop,
                colorOutput, colorErrors);
    }

    /**
     * Returns a copy at another level.
     *
     * @param level the level of the copy
     * @return the copy
     * @throws NullPointerException if {@code level} is {@code null}
     */
    public RunFrame at(Verbosity level) {
        return new RunFrame(output, errors, level, dialog, stop, colorOutput, colorErrors);
    }

    /**
     * Returns a copy that never asks.
     *
     * @return the copy
     */
    public RunFrame withoutAsking() {
        return new RunFrame(
                output, errors, level, dialog.silenced(), stop, colorOutput, colorErrors);
    }

    /**
     * Returns the frame of a silent call: two new writers that drop the text, no colour and no
     * question. The level and the stop stay.
     *
     * @return the copy
     */
    public RunFrame silenced() {
        return new RunFrame(DiscardWriter.printWriter(), DiscardWriter.printWriter(), level,
                dialog.silenced(), stop, false, false);
    }

    /**
     * Returns the writer for the result, also when the level is quiet.
     *
     * @return the writer
     */
    public PrintWriter output() {
        return output;
    }

    /**
     * Returns the writer for warnings and errors.
     *
     * @return the writer
     */
    public PrintWriter errors() {
        return errors;
    }

    /**
     * Returns the level of the run.
     *
     * @return the level
     */
    public Verbosity level() {
        return level;
    }

    /**
     * Returns what the questions of the run share.
     *
     * @return the dialog
     */
    public Dialog dialog() {
        return dialog;
    }

    /**
     * Returns the stop of the outermost run.
     *
     * @return the stop
     */
    public RunStop stop() {
        return stop;
    }

    /**
     * Tells whether the output writer takes colour.
     *
     * @return {@code true} for colour
     */
    public boolean isColorOutput() {
        return colorOutput;
    }

    /**
     * Tells whether the error writer takes colour.
     *
     * @return {@code true} for colour
     */
    public boolean isColorErrors() {
        return colorErrors;
    }
}
