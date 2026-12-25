// --- about start ---
// desc: One run of a command: values, typed words, writers, level, calls and the way to stop.
// outline: CommandRun (get, tokens, output, errors, shows, call, callSilently, fail, toString)
// --- about end ---
package org.aristonis.diwan.console;

import java.io.PrintWriter;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Objects;
import org.aristonis.diwan.console.exception.BadDefinitionReason;
import org.aristonis.diwan.console.exception.DiwanConsoleBadDefinitionException;
import org.aristonis.diwan.console.exception.DiwanConsoleCommandFailedException;
import org.aristonis.diwan.console.input.Input;
import org.aristonis.diwan.console.internal.run.RunContext;
import org.aristonis.diwan.console.internal.token.InputValues;

/**
 * One run of a command, as its {@link CommandBody} sees it.
 *
 * <p>Thread safety: a run belongs to one run of the command and to one thread.
 */
public final class CommandRun {

    private final String command;
    private final List<String> tokens;
    private final InputValues values;
    private final RunContext context;

    CommandRun(String command, List<String> tokens, InputValues values, RunContext context) {
        this.command = command;
        this.tokens = tokens;
        this.values = values;
        this.context = context;
    }

    /**
     * Returns the value of an input in this run.
     *
     * <p>A copy of an input made by {@code description} or {@code shortName} reads the same
     * value as the input it was made from.
     *
     * @param <T> the type of the value
     * @param input an input of the command
     * @return the typed value, or the value the input has when nothing was typed
     * @throws NullPointerException if {@code input} is {@code null}
     * @throws DiwanConsoleBadDefinitionException if the command does not hold the input
     */
    public <T> T get(Input<T> input) {
        Objects.requireNonNull(input, "input");
        if (!values.holds(input)) {
            throw new DiwanConsoleBadDefinitionException(
                    input.name(), BadDefinitionReason.UNKNOWN_INPUT);
        }
        // The reader stores under an input only a value of that input's type.
        @SuppressWarnings("unchecked")
        T value = (T) values.valueOf(input);
        return value;
    }

    /**
     * Returns every word typed after the command name, unchanged.
     *
     * @return the words in the order typed, unmodifiable
     */
    public List<String> tokens() {
        return tokens;
    }

    /**
     * Returns the writer for the result of the command.
     *
     * <p>Never close it, and never write to {@code System.out} instead: the text would miss the
     * writer that the caller of the command reads. Text can wait in the caller's writer until it
     * is flushed, so a long-running command calls {@code flush()}.
     *
     * @return the writer of the caller, or, when the level is {@link Verbosity#QUIET}, a writer
     *     of this run that drops the text
     */
    public PrintWriter output() {
        return context.output();
    }

    /**
     * Returns the writer for warnings and errors.
     *
     * <p>Never close it, and never write to {@code System.err} instead: the text would miss the
     * writer that the caller of the command reads.
     *
     * @return the writer of the caller, at every level
     */
    public PrintWriter errors() {
        return context.errors();
    }

    /**
     * Tells whether this run shows what belongs to a level.
     *
     * @param level the lowest level at which the text is shown
     * @return {@code true} if the level of this run is {@code level} or one that shows more
     * @throws NullPointerException if {@code level} is {@code null}
     */
    public boolean shows(Verbosity level) {
        Objects.requireNonNull(level, "level");
        return context.level().compareTo(level) >= 0;
    }

    /**
     * Runs another command with the two writers of the caller and the level of this run.
     *
     * <p>A quiet run hands on the writer of the caller and the quiet level, not its own writer
     * that drops text. A status other than 0 is returned and not thrown. A call made from
     * another thread is a new run of its own, not a call inside this one.
     *
     * <p>The name is a fixed text of the developer and never typed input, because an unknown name
     * is written in the error. The help, version and level words are read from the arguments too,
     * so {@code --} goes before a value that came from input.
     *
     * @param command the name of the command
     * @param arguments the words after the name; the array is copied
     * @return the exit status of that command
     * @throws NullPointerException if {@code command}, {@code arguments} or one of its words is
     *     {@code null}
     * @throws org.aristonis.diwan.contracts.error.DiwanException if that command cannot be run
     *     or fails; an {@link Error} of it passes unchanged
     */
    public int call(String command, String... arguments) {
        return callWith(command, arguments, false);
    }

    /**
     * Runs another command like {@link #call}, and drops what it writes, errors included.
     *
     * <p>The name is a fixed text of the developer and never typed input, because an unknown name
     * is written in the error. The help, version and level words are read from the arguments too,
     * so {@code --} goes before a value that came from input.
     *
     * @param command the name of the command
     * @param arguments the words after the name; the array is copied
     * @return the exit status of that command
     * @throws NullPointerException if {@code command}, {@code arguments} or one of its words is
     *     {@code null}
     * @throws org.aristonis.diwan.contracts.error.DiwanException if that command cannot be run
     *     or fails; an {@link Error} of it passes unchanged
     */
    public int callSilently(String command, String... arguments) {
        return callWith(command, arguments, true);
    }

    private int callWith(String name, String[] arguments, boolean silent) {
        Objects.requireNonNull(name, "command");
        List<String> words =
                new ArrayList<>(Arrays.asList(Objects.requireNonNull(arguments, "arguments")));
        for (String word : words) {
            Objects.requireNonNull(word, "arguments");
        }
        return context.call(name, Collections.unmodifiableList(words), silent);
    }

    /**
     * Stops the command by throwing {@link DiwanConsoleCommandFailedException}.
     *
     * <p>This method never returns. It declares a return type so that
     * {@code throw run.fail("...")} compiles where the compiler must see the end of a branch.
     *
     * @param message why the command stops: a fixed text without typed input, used as given
     *     and never as a format
     * @return nothing, because the method always throws
     * @throws NullPointerException if {@code message} is {@code null}
     * @throws DiwanConsoleCommandFailedException always, when {@code message} is not
     *     {@code null}
     */
    public DiwanConsoleCommandFailedException fail(String message) {
        throw new DiwanConsoleCommandFailedException(command, message);
    }

    /**
     * Returns the kind and the command name, never a typed word or a value.
     *
     * @return the short description of this run
     */
    @Override
    public String toString() {
        return "command run " + command;
    }
}
