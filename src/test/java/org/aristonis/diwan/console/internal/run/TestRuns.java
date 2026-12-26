// --- about start ---
// desc: Test helper that runs a command with writers nobody reads and no command to call.
// outline: TestRuns, context, stop, run
// --- about end ---
package org.aristonis.diwan.console.internal.run;

import java.io.PrintWriter;
import java.io.StringWriter;
import java.util.List;
import org.aristonis.diwan.console.Command;
import org.aristonis.diwan.console.Verbosity;
import org.aristonis.diwan.console.internal.stop.KernelStop;
import org.aristonis.diwan.console.internal.stop.RunStop;

/**
 * Gives the tests that do not look at writers or calls one way to start a run.
 */
public final class TestRuns {

    private TestRuns() {
    }

    /**
     * Returns a plain context at the normal level whose caller fails the test when it is used.
     *
     * @return the new context
     */
    public static RunContext context() {
        RunFrame frame = RunFrame.plain(
                new PrintWriter(new StringWriter()),
                new PrintWriter(new StringWriter()),
                Verbosity.NORMAL,
                stop());
        return new RunContext(frame, (command, arguments, called) -> {
            throw new AssertionError("no call expected");
        });
    }

    /**
     * Returns a stop of its own that fails the test when a cleanup throws.
     *
     * @return the new stop
     */
    public static RunStop stop() {
        return new KernelStop(failure -> {
            throw new AssertionError(failure);
        }).newRun();
    }

    /**
     * Runs a command once with a new {@link #context()}.
     *
     * @param command the command to run
     * @param tokens the words after the command name
     * @return the status of the run
     * @throws Exception if the run throws it
     */
    public static int run(Command command, List<String> tokens) throws Exception {
        return CommandRunner.run(command, tokens, context());
    }
}
