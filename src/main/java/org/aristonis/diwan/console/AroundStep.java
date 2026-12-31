// --- about start ---
// desc: A hook around each command of an application.
// outline: AroundStep (run)
// --- about end ---
package org.aristonis.diwan.console;

/**
 * A hook around each command: it binds something for the time of a command, or decides what a
 * failure means.
 *
 * <p>Give hooks to {@link CommandKernel.Builder#aroundCommand}. The first one added is the outer
 * one, and each calls the next one, the last one the command.
 *
 * <p>The hooks run once for a run, around the outermost command of a command line or of a call
 * from code. They do not run for a command that a command or a hook calls on the same thread, for
 * the built-in commands, for the help and version screens, or when no command runs, as for an
 * unknown name or wrong input. The words are read, and missing arguments are asked, first.
 *
 * <p>A hook may leave the command out and return a status of its own. It may call the command at
 * most once, on its own thread, with the run it got and before it returns; any other call is
 * refused with the code {@code HOOK_MISUSE} and the command does not run.
 *
 * <p>The failure of the command arrives as thrown. A failure of the hook is reported like one of
 * a command. A failure the hook catches is neither printed nor reported, also for a call from
 * code, so catch only what you report. After a caught {@link InterruptedException} set the
 * interrupt flag of the thread again.
 *
 * <p>A hook that uses a stop method of the run makes Ctrl+C wait for every command. With one that
 * does not, a command that takes no part in the stop is ended at once, and the {@code finally} of
 * the hook does not run. While a question is open it does not run either way. A cleanup must not
 * use what the hook opened, because it can run after the hook closed it.
 *
 * <pre>{@code
 * AroundStep timing = (run, command) -> {
 *     long start = System.nanoTime();
 *     try {
 *         return command.run(run);
 *     } finally {
 *         log(run.command() + " took " + (System.nanoTime() - start));
 *     }
 * };
 * }</pre>
 *
 * <p>Thread safety: one object serves all runs and threads, so it must not keep the state of a
 * run in fields.
 */
@FunctionalInterface
public interface AroundStep {

    /**
     * Runs the hook for one command.
     *
     * @param run the run of the command
     * @param command the rest of the run: the later hooks and then the command; it returns a
     *     status from 0 to 255
     * @return the exit status from 0 to 255, where 0 means success; any other number counts
     *     as 1
     * @throws Exception if the hook or the command fails
     */
    int run(CommandRun run, CommandBody command) throws Exception;
}
