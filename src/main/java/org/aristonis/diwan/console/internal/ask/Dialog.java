// --- about start ---
// desc: What the questions of one outermost run and its nested runs share: the terminal, the
//   number of tries and whether the input has ended; not exported.
// outline: Dialog, none, of, silenced, terminal, tries, isEnded, markEnded
// --- about end ---
package org.aristonis.diwan.console.internal.ask;

import java.util.Objects;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.IntSupplier;
import org.aristonis.diwan.console.terminal.Terminal;

/**
 * What the questions of one outermost run and of its nested runs share.
 *
 * <p>Once a read finds the input ended, no run that shares the dialog asks again. Instances are
 * safe to share between threads.
 */
public final class Dialog {

    // Null when nobody is asked.
    private final Terminal terminal;
    private final IntSupplier tries;
    // Atomic, because worker threads of a command can run other commands.
    private final AtomicBoolean ended;

    private Dialog(Terminal terminal, IntSupplier tries, AtomicBoolean ended) {
        this.terminal = terminal;
        this.tries = tries;
        this.ended = ended;
    }

    /**
     * Returns a dialog without a terminal, which asks nobody.
     *
     * @return the dialog
     */
    public static Dialog none() {
        return new Dialog(null, () -> 0, new AtomicBoolean());
    }

    /**
     * Returns a dialog at a terminal.
     *
     * @param terminal the terminal that is asked
     * @param tries gives the most tries of one question, at least one; read for each question
     *     that is shown
     * @return the dialog
     * @throws NullPointerException if an argument is {@code null}
     */
    public static Dialog of(Terminal terminal, IntSupplier tries) {
        return new Dialog(
                Objects.requireNonNull(terminal, "terminal"),
                Objects.requireNonNull(tries, "tries"),
                new AtomicBoolean());
    }

    /**
     * Returns a copy that never asks. It shares the end of the input with this dialog.
     *
     * @return the silenced dialog
     */
    public Dialog silenced() {
        return new Dialog(null, tries, ended);
    }

    Terminal terminal() {
        return terminal;
    }

    int tries() {
        return tries.getAsInt();
    }

    boolean isEnded() {
        return ended.get();
    }

    void markEnded() {
        ended.set(true);
    }
}
