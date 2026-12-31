// --- about start ---
// desc: Handle that takes back one cleanup registered on a run.
// outline: remove
// --- about end ---
package org.aristonis.diwan.console;

/** Handle that takes back one cleanup registered by {@link CommandRun#onStop}. */
public interface Registration {

    /**
     * Takes back the cleanup of this handle, so that a later stop does not run it.
     *
     * <p>This method never runs the cleanup. It does nothing when the cleanup is running, has
     * run, was taken back already or was dropped because the run ended without a stop. Calling
     * it more than once, or from any thread, is safe.
     *
     * <p>It does not wait. A cleanup that a stop has started on another thread may still run
     * after this method returns, so what it uses must not be reused yet. When
     * {@link CommandRun#isStopRequested} is {@code false} after this method returned, the cleanup
     * has not run and never will.
     *
     * <p>A cleanup taken back after the stop was requested but before its turn does not run, so
     * work that is needed at every stop does not belong in a cleanup the command removes.
     */
    void remove();
}
