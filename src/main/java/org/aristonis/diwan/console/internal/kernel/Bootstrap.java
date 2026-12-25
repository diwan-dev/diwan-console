// --- about start ---
// desc: Runs the start steps of one kernel once and keeps a failure of them for good.
// outline: Bootstrap, run, start, rethrow
// --- about end ---
package org.aristonis.diwan.console.internal.kernel;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.concurrent.locks.ReentrantLock;
import org.aristonis.diwan.console.StartStep;
import org.aristonis.diwan.console.exception.DiwanConsoleReentrantBootstrapException;

/**
 * The once-only guard around the start steps of one kernel.
 *
 * <p>It is not started, ready or failed. Ready and failed are final, so a failed step is never
 * tried again. Instances are safe to share between threads.
 */
final class Bootstrap {

    private final List<StartStep> steps;
    private final ReentrantLock lock = new ReentrantLock();
    private volatile Thread starter;
    private volatile boolean ready;
    // Guarded by lock.
    private Throwable failure;

    /**
     * Creates the guard of one kernel.
     *
     * @param steps the start steps in the order they run; copied
     * @throws NullPointerException if {@code steps} or an element of it is {@code null}
     */
    Bootstrap(List<StartStep> steps) {
        this.steps = new ArrayList<>(Objects.requireNonNull(steps, "steps"));
        this.steps.forEach(step -> Objects.requireNonNull(step, "step"));
    }

    /**
     * Runs the start steps on the first call. A call that arrives while they run waits, without a
     * limit, until they end; a call after success returns at once.
     *
     * <p>A failure of a step is thrown to this and every later call. When it is an
     * {@code InterruptedException}, each of these calls also sets the interrupt flag of its
     * thread.
     *
     * @throws DiwanConsoleReentrantBootstrapException if the thread that runs the steps calls
     *     this
     * @throws org.aristonis.diwan.contracts.error.DiwanException if a step failed: the same
     *     object for an exception with a Diwan code, otherwise a new wrapper of code
     *     {@code UNKNOWN}
     * @throws Error the {@code Error} of a step, the same object for every call
     */
    void run() {
        // Before the lock: the lock is reentrant, so the running thread would not be refused.
        if (starter == Thread.currentThread()) {
            throw new DiwanConsoleReentrantBootstrapException();
        }
        if (ready) {
            return;
        }
        lock.lock();
        try {
            if (!ready && failure == null) {
                start();
            }
            if (failure != null) {
                rethrow();
            }
        } finally {
            lock.unlock();
        }
    }

    private void start() {
        starter = Thread.currentThread();
        try {
            for (StartStep step : steps) {
                step.run();
            }
            ready = true;
        } catch (Throwable thrown) {
            // Every Throwable, so that an Error is final too.
            failure = thrown;
        } finally {
            starter = null;
        }
    }

    private void rethrow() {
        if (failure instanceof InterruptedException) {
            Thread.currentThread().interrupt();
        }
        throw Failures.toCaller(failure);
    }
}
