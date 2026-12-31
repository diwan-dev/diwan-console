// --- about start ---
// desc: Turns the hooks around a command into one, and refuses a wrong call of the command.
// outline: AroundSteps, of, enclose, OnceBody
// --- about end ---
package org.aristonis.diwan.console.internal.kernel;

import java.util.List;
import org.aristonis.diwan.console.AroundStep;
import org.aristonis.diwan.console.CommandBody;
import org.aristonis.diwan.console.CommandRun;
import org.aristonis.diwan.console.exception.DiwanConsoleHookMisuseException;
import org.aristonis.diwan.console.internal.run.CommandRunner;

/** Nests the hooks of one hooked run, the first one outside. */
final class AroundSteps {

    private AroundSteps() {
    }

    /**
     * Returns one hook that runs the given ones around a command.
     *
     * @param steps the hooks, the outer one first
     * @param command the main name of the hooked command
     * @return the hook for one run
     */
    static AroundStep of(List<AroundStep> steps, String command) {
        AroundStep all = (run, body) -> body.run(run);
        for (int i = steps.size() - 1; i >= 0; i--) {
            AroundStep step = steps.get(i);
            AroundStep inner = all;
            all = (run, body) -> enclose(step, inner, command, run, body);
        }
        return all;
    }

    private static int enclose(AroundStep step, AroundStep inner, String command, CommandRun run,
            CommandBody body) throws Exception {
        OnceBody once = new OnceBody(command, run, inner, body);
        try {
            return step.run(run, once);
        } finally {
            once.isStepDone = true;
        }
    }

    // What one hook gets as the command. The two marks belong to the thread of the hook.
    private static final class OnceBody implements CommandBody {

        private final Thread thread = Thread.currentThread();
        private final String command;
        private final CommandRun expected;
        private final AroundStep inner;
        private final CommandBody body;
        private boolean isCalled;
        private boolean isStepDone;

        private OnceBody(String command, CommandRun expected, AroundStep inner,
                CommandBody body) {
            this.command = command;
            this.expected = expected;
            this.inner = inner;
            this.body = body;
        }

        @Override
        public int run(CommandRun run) throws Exception {
            // The thread first: another one must not read the marks, which have no lock.
            if (Thread.currentThread() != thread || run != expected || isCalled || isStepDone) {
                throw new DiwanConsoleHookMisuseException(command);
            }
            // Before the command runs, so that a retry after its failure is refused too.
            isCalled = true;
            return CommandRunner.statusOf(inner.run(run, body));
        }
    }
}
