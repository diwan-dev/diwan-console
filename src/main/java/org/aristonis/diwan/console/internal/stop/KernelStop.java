// --- about start ---
// desc: The stop of one kernel: keeps its live runs and carries a request to each of them.
// outline: KernelStop, newRun, release, mark, runCleanups, request, isRequested
// --- about end ---
package org.aristonis.diwan.console.internal.stop;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.function.Consumer;

/**
 * The stop of one kernel. A request reaches every live run, stays for every later run and does
 * not touch another kernel.
 *
 * <p>Instances are safe to share between threads.
 */
public final class KernelStop {

    private final Consumer<? super Exception> failures;
    // Guarded by this. This lock is taken before the lock of a run, never after it.
    private final Set<RunStop> runs = new LinkedHashSet<>();
    private boolean requested;

    /**
     * Creates the stop of one kernel.
     *
     * @param failures the receiver of every {@code Exception} a cleanup throws; it is called on
     *     the thread that runs the cleanup and throws no {@code Exception} itself
     * @throws NullPointerException if {@code failures} is {@code null}
     */
    public KernelStop(Consumer<? super Exception> failures) {
        this.failures = Objects.requireNonNull(failures, "failures");
    }

    /**
     * Creates the stop of one outermost run. It is live until it is released.
     *
     * @return the stop, already requested when this kernel is
     */
    public synchronized RunStop newRun() {
        RunStop run = new RunStop(failures);
        if (requested) {
            run.mark();
        }
        runs.add(run);
        return run;
    }

    /**
     * Forgets a run that has ended, so that later requests do not reach it.
     *
     * @param run the stop of the run
     * @throws NullPointerException if {@code run} is {@code null}
     */
    public synchronized void release(RunStop run) {
        runs.remove(Objects.requireNonNull(run, "run"));
    }

    /**
     * Requests the stop of this kernel and of every live run and wakes their waiters. It runs no
     * cleanup.
     */
    public synchronized void mark() {
        requested = true;
        for (RunStop run : runs) {
            run.mark();
        }
    }

    /**
     * Runs the pending cleanups of every live run whose stop is requested, one run after another,
     * on this thread. A run that another thread drains already is left to it.
     *
     * @throws Error the first {@code Error} of a cleanup, after the others ran
     */
    public void runCleanups() {
        List<RunStop> live;
        synchronized (this) {
            live = new ArrayList<>(runs);
        }
        Error first = null;
        for (RunStop run : live) {
            try {
                run.drain();
            } catch (Error error) {
                if (first == null) {
                    first = error;
                }
            }
        }
        if (first != null) {
            throw first;
        }
    }

    /**
     * Requests the stop, as {@link #mark()} does, and then runs the cleanups, as
     * {@link #runCleanups()} does.
     *
     * @throws Error the first {@code Error} of a cleanup, after the others ran
     */
    public void request() {
        mark();
        runCleanups();
    }

    /**
     * Tells whether the stop of this kernel was requested.
     *
     * @return {@code true} after the first request
     */
    public synchronized boolean isRequested() {
        return requested;
    }
}
