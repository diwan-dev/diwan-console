// --- about start ---
// desc: The code of a command: takes the run and returns the exit status.
// outline: CommandBody (run)
// --- about end ---
package org.aristonis.diwan.console;

/**
 * The code that a command runs.
 *
 * <p>Thread safety: one body serves many runs and threads at once, so it must not keep the
 * state of a run in fields. That state belongs to the {@link CommandRun} or to local variables.
 * The body that an {@link AroundStep} gets is the exception: it serves one call, on the thread of
 * the hook.
 */
@FunctionalInterface
public interface CommandBody {

    /**
     * Runs the command once.
     *
     * @param run the inputs and words of this run
     * @return the exit status from 0 to 255, where 0 means success; any other number counts
     *     as 1
     * @throws Exception if the command fails
     */
    int run(CommandRun run) throws Exception;
}
