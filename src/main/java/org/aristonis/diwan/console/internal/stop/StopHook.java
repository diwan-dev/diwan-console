// --- about start ---
// desc: The shutdown hook of one run: turns the end of the process into a stop request and
//   waits, up to the limit, for a run that takes part.
// outline: StopHook, add, remove, run, awaitRun, runCleanups, isExiting
// --- about end ---
package org.aristonis.diwan.console.internal.stop;

import java.util.Objects;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;
import java.util.function.IntSupplier;

/**
 * Turns the end of the process into a stop request for one kernel, and holds it back while the
 * run of the command thread finishes.
 *
 * <p>It waits only for a run that takes part or is in its end steps, and never longer than the
 * limit. When the command thread itself ends the process, it does nothing.
 */
public final class StopHook implements Runnable {

    private static final long SLICE_NANOS = TimeUnit.MILLISECONDS.toNanos(100);

    private final Thread command;
    private final KernelStop kernel;
    private final RunStop run;
    private final IntSupplier limitSeconds;
    private final Consumer<? super Thread> adder;
    private final Consumer<? super Thread> remover;
    private final Thread hook;

    /**
     * Creates the hook of one run. It is not yet added.
     *
     * @param command the thread that runs the command
     * @param kernel the stop of the kernel
     * @param run the stop of the run
     * @param limitSeconds the longest time to wait, asked when the process ends; zero does not
     *     wait
     * @throws NullPointerException if an argument is {@code null}
     */
    public StopHook(Thread command, KernelStop kernel, RunStop run, IntSupplier limitSeconds) {
        this(command, kernel, run, limitSeconds,
                thread -> Runtime.getRuntime().addShutdownHook(thread),
                thread -> Runtime.getRuntime().removeShutdownHook(thread));
    }

    // For tests: a running shutdown, which refuses both calls, cannot be produced in process.
    StopHook(Thread command, KernelStop kernel, RunStop run, IntSupplier limitSeconds,
            Consumer<? super Thread> adder, Consumer<? super Thread> remover) {
        this.command = Objects.requireNonNull(command, "command");
        this.kernel = Objects.requireNonNull(kernel, "kernel");
        this.run = Objects.requireNonNull(run, "run");
        this.limitSeconds = Objects.requireNonNull(limitSeconds, "limitSeconds");
        this.adder = adder;
        this.remover = remover;
        this.hook = new Thread(this, "diwan-console-stop");
    }

    /**
     * Adds this as a shutdown hook.
     *
     * @return {@code false} when the process is ending already, so the hook was not added
     */
    public boolean add() {
        try {
            adder.accept(hook);
            return true;
        } catch (IllegalStateException shuttingDown) {
            return false;
        }
    }

    /** Removes the hook. When the process is ending already, the hook stays and runs. */
    public void remove() {
        try {
            remover.accept(hook);
        } catch (IllegalStateException shuttingDown) {
            // The hook ends by itself once the run is marked done.
        }
    }

    @Override
    public void run() {
        // An exit by the command is no stop request, and a cleanup started now would be cut.
        if (isExiting(command.getStackTrace())) {
            return;
        }
        long start = System.nanoTime();
        kernel.mark();
        // On a thread of their own, so that a cleanup that blocks cannot outlast the limit.
        Thread cleanups = new Thread(this::runCleanups, "diwan-console-cleanup");
        cleanups.setDaemon(true);
        cleanups.start();
        long limit = TimeUnit.SECONDS.toNanos(limitSeconds.getAsInt());
        if (run.isTakingPart() || run.isInEndSteps()) {
            awaitRun(start, limit);
        }
    }

    // In slices, because a command that saw the stop can then exit by itself, and that exit
    // does not return before the hooks end.
    private void awaitRun(long start, long limit) {
        try {
            long left = limit - (System.nanoTime() - start);
            while (left > 0
                    && !run.awaitEnd(Math.min(SLICE_NANOS, left))
                    && !isExiting(command.getStackTrace())) {
                left = limit - (System.nanoTime() - start);
            }
        } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
        }
    }

    private void runCleanups() {
        try {
            kernel.runCleanups();
        } catch (Error dropped) {
            // Dropped: the process is ending, and the default handler of the thread would print
            // the message, which can hold words that were typed.
        }
    }

    static boolean isExiting(StackTraceElement[] frames) {
        for (StackTraceElement frame : frames) {
            if ("java.lang.Runtime".equals(frame.getClassName())
                    && "exit".equals(frame.getMethodName())) {
                return true;
            }
        }
        return false;
    }
}
