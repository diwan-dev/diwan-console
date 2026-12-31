// --- about start ---
// desc: A step that prepares the application before the first command.
// outline: StartStep (run)
// --- about end ---
package org.aristonis.diwan.console;

/**
 * A step that prepares the application before the first command.
 *
 * <p>Thread safety: a kernel runs its start steps once, on the thread of the first call that needs
 * them. A step shared by several kernels can run on several threads at once.
 */
@FunctionalInterface
public interface StartStep {

    /**
     * Prepares the application.
     *
     * @throws Exception if the step fails; the kernel then stays failed
     */
    void run() throws Exception;
}
