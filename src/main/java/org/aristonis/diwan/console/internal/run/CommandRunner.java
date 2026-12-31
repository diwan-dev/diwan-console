// --- about start ---
// desc: Runs one command from its typed words to its exit status, asking for a missing
//   argument that has a question.
// outline: CommandRunner, run (without and with a step around the body), statusOf, copyOf
// --- about end ---
package org.aristonis.diwan.console.internal.run;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Objects;
import org.aristonis.diwan.console.AroundStep;
import org.aristonis.diwan.console.Command;
import org.aristonis.diwan.console.CommandBody;
import org.aristonis.diwan.console.CommandRun;
import org.aristonis.diwan.console.internal.token.InputValues;
import org.aristonis.diwan.console.internal.token.TokenReader;

/**
 * Runs one command: reads the typed words, asks for a missing argument that has a question,
 * then calls the body with the values, through a step around it when one is given.
 *
 * <p>The class holds no state, so one command can be run from several threads at once.
 */
public final class CommandRunner {

    private static final String TOKENS = "tokens";
    private static final int MAX_STATUS = 255;
    private static final int FAILURE_STATUS = 1;

    private CommandRunner() {
    }

    /**
     * Runs a command once with no step around its body, like
     * {@link #run(Command, List, RunContext, AroundStep)}.
     *
     * @param command the command to run
     * @param tokens the words typed after the command name, in order
     * @param context what the run sees of its frame; a writer is flushed only before a question
     * @return the status of the body when it is from 0 to 255, otherwise 1
     * @throws NullPointerException if an argument or a word is {@code null}
     * @throws org.aristonis.diwan.console.exception.DiwanConsoleWrongInputException if the
     *     words do not fit the inputs of the command
     * @throws org.aristonis.diwan.console.exception.DiwanConsoleNoAnswerException if the
     *     question of a missing argument is interrupted or gets no valid answer
     * @throws Exception if the body throws it
     */
    public static int run(Command command, List<String> tokens, RunContext context)
            throws Exception {
        return run(command, tokens, context, (run, body) -> body.run(run));
    }

    /**
     * Runs a command once. The words are copied before they are read, so a later change to the
     * list is not seen. Neither the step nor the body is called when the words are refused.
     *
     * <p>No exception is caught: what the reading, the step or the body throws, an
     * {@link Error} included, reaches the caller unchanged.
     *
     * @param command the command to run
     * @param tokens the words typed after the command name, in order
     * @param context what the run sees of its frame; a writer is flushed only before a question
     * @param around the step that gets the run and the body, and decides whether to call it
     * @return the status of the step when it is from 0 to 255, otherwise 1
     * @throws NullPointerException if an argument or a word is {@code null}
     * @throws org.aristonis.diwan.console.exception.DiwanConsoleWrongInputException if the
     *     words do not fit the inputs of the command
     * @throws org.aristonis.diwan.console.exception.DiwanConsoleNoAnswerException if the
     *     question of a missing argument is interrupted or gets no valid answer
     * @throws Exception if the step or the body throws it
     */
    public static int run(Command command, List<String> tokens, RunContext context,
            AroundStep around) throws Exception {
        Objects.requireNonNull(command, "command");
        Objects.requireNonNull(context, "context");
        Objects.requireNonNull(around, "around");
        List<String> copy = copyOf(tokens);
        InputValues values =
                TokenReader.read(command.spec(), copy, context.asker(command.spec().name()));
        CommandBody body = CommandAccess.bodyOf(command);
        CommandRun run = CommandAccess.newRun(command.spec().name(), copy, values, context);
        return statusOf(around.run(run, body));
    }

    /**
     * Applies the rule of exit statuses.
     *
     * @param status any number that a body or a step returned
     * @return {@code status} when it is from 0 to 255, otherwise 1
     */
    public static int statusOf(int status) {
        return status >= 0 && status <= MAX_STATUS ? status : FAILURE_STATUS;
    }

    private static List<String> copyOf(List<String> tokens) {
        List<String> copy = new ArrayList<>(Objects.requireNonNull(tokens, TOKENS));
        // The copy is checked, not the caller's list, which can change after a check.
        for (String token : copy) {
            Objects.requireNonNull(token, TOKENS);
        }
        return Collections.unmodifiableList(copy);
    }

}
