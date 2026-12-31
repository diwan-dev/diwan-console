// --- about start ---
// desc: A step that ends a command-line run.
// outline: EndStep (run)
// --- about end ---
package org.aristonis.diwan.console;

import java.util.List;

/**
 * A step that ends a command-line run.
 *
 * <p>Thread safety: one step serves many runs and threads at once, so it must not keep the state
 * of a run in fields.
 */
@FunctionalInterface
public interface EndStep {

    /**
     * Ends one run.
     *
     * @param arguments the words of the run, unmodifiable
     * @param status the status of the run
     * @throws Exception if the step fails; the failure is reported and the next step still runs
     */
    void run(List<String> arguments, int status) throws Exception;
}
