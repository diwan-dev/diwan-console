// --- about start ---
// desc: Hidden way to the body of a Command and to the constructor of CommandRun.
// outline: CommandAccess (RunFactory, install, bodyOf, newRun)
// --- about end ---
package org.aristonis.diwan.console.internal.run;

import java.util.List;
import java.util.function.Function;
import org.aristonis.diwan.console.Command;
import org.aristonis.diwan.console.CommandBody;
import org.aristonis.diwan.console.CommandRun;
import org.aristonis.diwan.console.internal.token.InputValues;

/**
 * The way to the body of a {@link Command} and to a new {@link CommandRun}.
 *
 * <p>Both types are public in an exported package, and the code that runs a command is in
 * another package, so the body and the constructor would have to be public too. Instead,
 * {@code Command} leaves two functions here that reach them. This package is not exported, so a
 * client of the module does not reach it.
 *
 * <p>Thread safety: safe to share.
 */
public final class CommandAccess {

    private static volatile Function<Command, CommandBody> bodies;
    private static volatile RunFactory runs;

    private CommandAccess() {
    }

    /** Makes the run that a command body receives. */
    public interface RunFactory {

        /**
         * Creates one run.
         *
         * @param command the name of the command
         * @param tokens the typed words, unmodifiable
         * @param values the values of the inputs
         * @param context what the run sees of its frame, and the way to call
         * @return the new run
         */
        CommandRun create(String command, List<String> tokens, InputValues values,
                RunContext context);
    }

    /**
     * Sets the two functions; only the static initialiser of {@code Command} calls it, so they
     * are set before a command exists.
     *
     * @param bodies the function that reads the body of a command
     * @param runs the function that makes a run
     */
    public static void install(Function<Command, CommandBody> bodies, RunFactory runs) {
        CommandAccess.bodies = bodies;
        CommandAccess.runs = runs;
    }

    /**
     * Returns the body of a command.
     *
     * @param command the command, never null
     * @return the code of the command
     */
    public static CommandBody bodyOf(Command command) {
        return bodies.apply(command);
    }

    /**
     * Creates a run; a {@code Command} must exist before the first call.
     *
     * @param command the name of the command
     * @param tokens the typed words, unmodifiable, kept as given
     * @param values the values of the inputs
     * @param context what the run sees of its frame, and the way to call
     * @return the new run
     */
    public static CommandRun newRun(String command, List<String> tokens, InputValues values,
            RunContext context) {
        return runs.create(command, tokens, values, context);
    }
}
