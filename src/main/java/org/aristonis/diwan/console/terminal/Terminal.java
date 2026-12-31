// --- about start ---
// desc: What the console needs from a terminal: two writers, what each stream and the input can
//   do, and a plain and a hidden read; the contract a client implements.
// outline: Terminal, output, errors, isColorOutput, isColorErrors, isInteractive, readLine,
//   readHidden, system, scripted
// --- about end ---
package org.aristonis.diwan.console.terminal;

import java.io.PrintWriter;

/**
 * The place where a person reads what a command writes and types what it asks for.
 *
 * <p>{@link #system()} is the terminal of the process and {@link #scripted(String...)} one for
 * tests. A client can implement this interface, for example over a terminal library. Diwan Console
 * relies on the following from every implementation, and keeps it on its side:
 *
 * <ul>
 * <li>{@link #output()}, {@link #errors()}, {@link #isColorOutput()} and {@link #isColorErrors()}
 * are read once each at the start of a run. Neither writer is {@code null}.
 * <li>The terminal and its writers are never closed by the console. Whoever made them closes them.
 * <li>The console holds the monitor of the terminal object while one question, with its further
 * tries, is open, so that two questions never mix. The other methods must not need that monitor:
 * other threads call them, or write, while a question waits for its answer. A terminal that wraps
 * another one does not share its lock, so an application uses one terminal object for one screen.
 * <li>A prompt is plain text that can have several lines. It can hold data, so an implementation
 * escapes it for its own library and never reads it as a format or as markup.
 * <li>A read never returns {@code null}. It gives an {@link Reply#answer answer}, the
 * {@link Reply#end() end of the input} or an {@link Reply#interrupted() interruption}.
 * <li>An exception that a read throws holds nothing of what was typed, neither in its message nor
 * in its cause, because it reaches the receiver of causes.
 * <li>A hidden answer is an array that the caller clears. A library behind the implementation may
 * keep a copy of its own.
 * </ul>
 *
 * <p>An exception from {@link #isInteractive()} or from a read fails the command; a default answer
 * is never taken in its place.
 */
public interface Terminal {

    /**
     * Returns the writer for the results of a command.
     *
     * @return the writer of the normal output, never {@code null}
     */
    PrintWriter output();

    /**
     * Returns the writer for errors and warnings.
     *
     * @return the writer of the error output, never {@code null}
     */
    PrintWriter errors();

    /**
     * Tells whether the normal output takes colour codes.
     *
     * @return {@code true} if {@link #output()} shows colour
     */
    boolean isColorOutput();

    /**
     * Tells whether the error output takes colour codes.
     *
     * @return {@code true} if {@link #errors()} shows colour
     */
    boolean isColorErrors();

    /**
     * Tells whether a person can be asked. It is asked before a question is shown.
     *
     * @return {@code true} if a read can reach a person
     */
    boolean isInteractive();

    /**
     * Shows a prompt and reads one line.
     *
     * @param prompt the text to show before the input, as it is
     * @return the typed line without its line end, the end of the input or an interruption
     * @throws NullPointerException if {@code prompt} is {@code null}
     */
    Reply<String> readLine(String prompt);

    /**
     * Shows a prompt and reads one line without showing what is typed. An implementation that
     * cannot hide the input does not fall back to a read that shows it.
     *
     * @param prompt the text to show before the input, as it is
     * @return the typed characters without the line end, in an array the caller clears; or the end
     *     of the input or an interruption
     * @throws NullPointerException if {@code prompt} is {@code null}
     */
    Reply<char[]> readHidden(String prompt);

    /**
     * Returns the terminal of the process, one object for the whole process.
     *
     * <p>It looks at {@link System#console()} only when it is first asked about the terminal, not
     * in this call. It has no terminal when the JVM gives no console, and it never reads
     * {@link System#in} instead, so a piped text does not answer a question. On JDK 22 to 24 it
     * has no terminal unless the system property {@code jdk.console} is {@code java.base}.
     *
     * <p>A stream takes colour when the environment variable {@code NO_COLOR} is not set and
     * {@code FORCE_COLOR} is set, each counted only when not empty; else when there is a
     * terminal, {@code TERM} is not {@code dumb} and the environment shows that the terminal knows
     * colour codes.
     *
     * @return the terminal of the process
     */
    static Terminal system() {
        return SystemTerminal.instance();
    }

    /**
     * Returns a new terminal for tests that gives prepared answers.
     *
     * @param answers the answers in the order they are read; the array is copied
     * @return the terminal
     * @throws NullPointerException if {@code answers} or one of them is {@code null}
     */
    static ScriptedTerminal scripted(String... answers) {
        return new ScriptedTerminal(answers);
    }
}
