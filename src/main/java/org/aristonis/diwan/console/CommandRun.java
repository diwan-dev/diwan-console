// --- about start ---
// desc: One run of a command: the input values, the typed words and the way to stop.
// outline: CommandRun (get, tokens, fail, toString)
// --- about end ---
package org.aristonis.diwan.console;

import java.util.List;
import java.util.Objects;
import org.aristonis.diwan.console.exception.BadDefinitionReason;
import org.aristonis.diwan.console.exception.DiwanConsoleBadDefinitionException;
import org.aristonis.diwan.console.exception.DiwanConsoleCommandFailedException;
import org.aristonis.diwan.console.input.Input;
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

    CommandRun(String command, List<String> tokens, InputValues values) {
        this.command = command;
        this.tokens = tokens;
        this.values = values;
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
