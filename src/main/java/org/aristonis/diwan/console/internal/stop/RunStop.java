// --- about start ---
// desc: The stop of one outermost run: the flag, its cleanups, the waits on it and the marks
//   the shutdown hook reads.
// outline: RunStop, isRequested, request, mark, drain, await, takePart, isTakingPart, newScope,
//   openQuestion, closeQuestion, endStepsStarted, isInEndSteps, done, awaitEnd, Scope
// --- about end ---
package org.aristonis.diwan.console.internal.stop;

import java.time.Duration;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Iterator;
import java.util.Objects;
import java.util.concurrent.TimeUnit;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;

/**
 * The stop of one outermost run, shared with its nested runs. A request stays.
 *
 * <p>Cleanups run newest first and at most once for each registration. Only one thread at a time
 * drains them, and none runs while a lock of this object is held. Instances are safe to share
 * between threads.
 */
public final class RunStop {

    private static final Runnable NOTHING_TO_REMOVE = () -> { };

    private final Consumer<? super Exception> failures;
    // The monitor of this object is the only lock of a run. It guards the fields below and is
    // notified on every change a waiter can be waiting for.
    private final Deque<Cleanup> pending = new ArrayDeque<>();
    private int running;
    private boolean draining;
    private boolean questionOpen;
    private boolean inEndSteps;
    private boolean ended;
    // Written under the monitor, read without it.
    private volatile boolean requested;
    private volatile boolean takingPart;

    RunStop(Consumer<? super Exception> failures) {
        this.failures = failures;
    }

    /**
     * Tells whether a stop was requested. Asking does not make the run take part.
     *
     * @return {@code true} after the first request
     */
    public boolean isRequested() {
        return requested;
    }

    /**
     * Requests the stop of this run only, and runs its pending cleanups on this thread. When
     * another thread drains them already, it returns at once.
     *
     * @throws Error the first {@code Error} of a cleanup, after the others ran
     */
    public void request() {
        mark();
        drain();
    }

    synchronized void mark() {
        requested = true;
        notifyAll();
    }

    void drain() {
        Runnable next;
        synchronized (this) {
            if (!requested || draining || pending.isEmpty()) {
                return;
            }
            draining = true;
            next = takeNext();
        }
        Error first = null;
        while (next != null) {
            Error error = runOne(next);
            if (first == null) {
                first = error;
            }
            synchronized (this) {
                running--;
                next = takeNext();
                // Cleared under the lock that found nothing left, so no later cleanup is
                // left to a drainer that has gone.
                draining = next != null;
                notifyAll();
            }
        }
        if (first != null) {
            throw first;
        }
    }

    // Counted as running in the step that takes it out, so a waiter never sees it as neither.
    private Runnable takeNext() {
        Cleanup next = pending.pollFirst();
        if (next == null) {
            return null;
        }
        running++;
        Runnable action = next.action;
        next.action = null;
        return action;
    }

    // A method of its own, so that the handle cannot capture the code given to add.
    private Runnable remover(Cleanup added) {
        return () -> remove(added);
    }

    // One step, so that either a drainer takes the cleanup or this call does, never both.
    private synchronized void remove(Cleanup cleanup) {
        if (cleanup.action != null) {
            pending.remove(cleanup);
            cleanup.action = null;
            notifyAll();
        }
    }

    private Error runOne(Runnable action) {
        try {
            try {
                action.run();
            } catch (Exception failure) {
                // A Runnable can throw a checked exception without declaring it.
                if (failure instanceof InterruptedException) {
                    Thread.currentThread().interrupt();
                }
                failures.accept(failure);
            }
            return null;
        } catch (Error error) {
            return error;
        }
    }

    /**
     * Waits until the stop is requested, but not longer than the given time.
     *
     * @param timeout the longest time to wait; zero or negative does not wait, and a time too
     *     long to count in nanoseconds is the longest one that can be counted
     * @return {@code true} if the stop is requested, {@code false} if the time passed first
     * @throws InterruptedException if this thread is or gets interrupted
     * @throws NullPointerException if {@code timeout} is {@code null}
     */
    public boolean await(Duration timeout) throws InterruptedException {
        long nanos = nanosOf(Objects.requireNonNull(timeout, "timeout"));
        if (Thread.interrupted()) {
            throw new InterruptedException();
        }
        synchronized (this) {
            return waitFor(() -> requested, nanos);
        }
    }

    private static long nanosOf(Duration timeout) {
        if (timeout.isNegative()) {
            return 0;
        }
        try {
            return timeout.toNanos();
        } catch (ArithmeticException tooLong) {
            return Long.MAX_VALUE;
        }
    }

    // The caller holds the monitor.
    private boolean waitFor(BooleanSupplier reached, long timeoutNanos)
            throws InterruptedException {
        long start = System.nanoTime();
        long left = timeoutNanos;
        while (!reached.getAsBoolean()) {
            if (left <= 0) {
                return false;
            }
            TimeUnit.NANOSECONDS.timedWait(this, left);
            left = timeoutNanos - (System.nanoTime() - start);
        }
        return true;
    }

    /** Records that the command reacts to a stop, so the end of the process waits for it. */
    public void takePart() {
        takingPart = true;
    }

    /**
     * Tells whether the command reacts to a stop.
     *
     * @return {@code true} after {@link #takePart()}
     */
    public boolean isTakingPart() {
        return takingPart;
    }

    /**
     * Creates the place for the cleanups of one level of the run.
     *
     * @return a new open scope
     */
    public Scope newScope() {
        return new Scope();
    }

    /**
     * Records that a question is about to be read, unless a stop is requested. Both are decided
     * in one step, so no question opens after a request.
     *
     * @return {@code false} if the stop is requested; no question is then open
     */
    public synchronized boolean openQuestion() {
        if (requested) {
            return false;
        }
        questionOpen = true;
        notifyAll();
        return true;
    }

    /** Records that no question is being read any more. */
    public synchronized void closeQuestion() {
        questionOpen = false;
        notifyAll();
    }

    /** Records that the end steps of the run have started. */
    public synchronized void endStepsStarted() {
        inEndSteps = true;
        notifyAll();
    }

    /**
     * Tells whether the end steps of the run have started.
     *
     * @return {@code true} after {@link #endStepsStarted()}
     */
    public synchronized boolean isInEndSteps() {
        return inEndSteps;
    }

    /** Records that the run and its end steps are over. */
    public synchronized void done() {
        ended = true;
        notifyAll();
    }

    /**
     * Waits until nothing is left that the end of the process should wait for: no cleanup is
     * pending or running, and the run is done or a question is open. A blocked read cannot be
     * woken, which is why an open question ends the wait.
     *
     * @param timeoutNanos the longest time to wait; zero or negative does not wait
     * @return {@code true} if that state is reached, {@code false} if the time passed first
     * @throws InterruptedException if this thread is interrupted while it waits
     */
    public synchronized boolean awaitEnd(long timeoutNanos) throws InterruptedException {
        return waitFor(
                () -> pending.isEmpty() && running == 0 && (ended || questionOpen),
                timeoutNanos);
    }

    /** The cleanups registered by one level of a run. */
    public final class Scope {

        // Guarded by the monitor of the run.
        private boolean closed;

        private Scope() {
        }

        /**
         * Registers a cleanup. When the stop is already requested, it runs at once on this
         * thread, also in a closed scope. Without a request a closed scope ignores it.
         *
         * <p>Running the returned code takes the cleanup back when it still waits, also after a
         * request or a close. It never runs the cleanup and does not wait for one that runs.
         * It is safe to run more than once and from any thread.
         *
         * @param cleanup the cleanup
         * @return the code that takes this registration back, never {@code null}
         * @throws NullPointerException if {@code cleanup} is {@code null}
         * @throws Error the {@code Error} of a cleanup that ran at once
         */
        public Runnable add(Runnable cleanup) {
            Objects.requireNonNull(cleanup, "cleanup");
            synchronized (RunStop.this) {
                if (!requested) {
                    if (closed) {
                        return NOTHING_TO_REMOVE;
                    }
                    Cleanup added = new Cleanup(this, cleanup);
                    pending.addFirst(added);
                    return remover(added);
                }
                running++;
            }
            Error error;
            try {
                error = runOne(cleanup);
            } finally {
                synchronized (RunStop.this) {
                    running--;
                    RunStop.this.notifyAll();
                }
            }
            if (error != null) {
                throw error;
            }
            return NOTHING_TO_REMOVE;
        }

        /**
         * Ends the level. Without a request its pending cleanups are dropped. After a request
         * the pending cleanups of the run are run on this thread, so that a level that ends
         * right after the request loses none; when another thread drains them already, it
         * returns at once.
         *
         * @throws Error the first {@code Error} of a cleanup, after the others ran
         */
        public void close() {
            synchronized (RunStop.this) {
                closed = true;
                if (!requested) {
                    dropPending();
                    RunStop.this.notifyAll();
                    return;
                }
            }
            drain();
        }

        // The caller holds the monitor.
        private void dropPending() {
            for (Iterator<Cleanup> waiting = pending.iterator(); waiting.hasNext(); ) {
                Cleanup cleanup = waiting.next();
                if (cleanup.scope == this) {
                    cleanup.action = null;
                    waiting.remove();
                }
            }
        }
    }

    // No equals: one Runnable registered twice is two cleanups.
    private static final class Cleanup {

        private final Scope scope;
        // Guarded by the monitor of the run. Null once the cleanup no longer waits, so that a
        // kept handle holds neither the code nor what the code captured.
        private Runnable action;

        private Cleanup(Scope scope, Runnable action) {
            this.scope = scope;
            this.action = action;
        }
    }
}
