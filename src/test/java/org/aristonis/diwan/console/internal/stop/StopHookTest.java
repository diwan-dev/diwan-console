// --- about start ---
// desc: Tests the shutdown hook, run directly: when it marks, how long it waits and on which
//   thread the cleanups run.
// outline: StopHookTest, hook, exitFrames, commandWith, daemon, awaitWaiting, await, join
// --- about end ---
package org.aristonis.diwan.console.internal.stop;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Supplier;
import org.junit.jupiter.api.Test;

class StopHookTest {

    private static final long GUARD_SECONDS = 10;
    private static final int LONG_LIMIT = 30;

    private final KernelStop kernel = new KernelStop(failure -> { });
    private final RunStop run = kernel.newRun();

    @Test
    void itReturnsAtOnceWhenTheRunDoesNotTakePart() throws Exception {
        join(daemon(hook(LONG_LIMIT)));

        assertTrue(run.isRequested());
    }

    @Test
    void itWaitsUntilARunThatTakesPartIsDone() throws Exception {
        run.takePart();
        Thread hook = daemon(hook(LONG_LIMIT));
        awaitWaiting(hook);

        run.done();

        join(hook);
    }

    @Test
    void itWaitsForARunInItsEndSteps() throws Exception {
        run.endStepsStarted();
        Thread hook = daemon(hook(LONG_LIMIT));
        awaitWaiting(hook);

        run.done();

        join(hook);
    }

    @Test
    void theHighestLimitStillWaitsUntilDone() throws Exception {
        run.takePart();
        Thread hook = daemon(hook(Integer.MAX_VALUE));
        awaitWaiting(hook);

        run.done();

        join(hook);
    }

    @Test
    void withAnOpenQuestionItReturnsAfterTheCleanups() throws Exception {
        CountDownLatch release = new CountDownLatch(1);
        run.takePart();
        run.newScope().add(() -> await(release));
        run.openQuestion();
        Thread hook = daemon(hook(LONG_LIMIT));
        awaitWaiting(hook);

        release.countDown();

        join(hook);
    }

    @Test
    void theLimitEndsTheWaitForACleanupThatBlocks() throws Exception {
        CountDownLatch release = new CountDownLatch(1);
        run.takePart();
        run.newScope().add(() -> await(release));
        long start = System.nanoTime();

        join(daemon(hook(1)));

        long elapsed = System.nanoTime() - start;
        release.countDown();
        assertTrue(elapsed >= TimeUnit.MILLISECONDS.toNanos(900), "returned before the limit");
        // The cleanup never ends by itself, so any return within the guard proves the cut.
        assertTrue(elapsed < TimeUnit.SECONDS.toNanos(GUARD_SECONDS), "returned late");
    }

    @Test
    void aLimitOfZeroDoesNotWait() throws Exception {
        run.takePart();

        join(daemon(hook(0)));

        assertTrue(run.isRequested());
    }

    @Test
    void theCleanupsRunOnAThreadThatIsNeitherTheCommandNorTheHook() throws Exception {
        AtomicReference<Thread> cleanupThread = new AtomicReference<>();
        run.takePart();
        run.newScope().add(() -> cleanupThread.set(Thread.currentThread()));
        run.done();
        Thread hook = daemon(hook(LONG_LIMIT));

        join(hook);

        assertNotSame(Thread.currentThread(), cleanupThread.get());
        assertNotSame(hook, cleanupThread.get());
        assertTrue(cleanupThread.get().isDaemon());
    }

    @Test
    void anErrorOfACleanupIsDroppedOnTheCleanupThread() throws Exception {
        AtomicReference<Thread> cleanupThread = new AtomicReference<>();
        AtomicReference<Throwable> uncaught = new AtomicReference<>();
        run.takePart();
        run.newScope().add(() -> {
            cleanupThread.set(Thread.currentThread());
            Thread.currentThread()
                    .setUncaughtExceptionHandler((thread, thrown) -> uncaught.set(thrown));
            throw new AssertionError();
        });
        run.done();

        join(daemon(hook(LONG_LIMIT)));

        join(cleanupThread.get());
        assertNull(uncaught.get());
    }

    @Test
    void itLooksOnlyAtItsOwnRun() throws Exception {
        kernel.newRun().takePart();

        join(daemon(hook(LONG_LIMIT)));
    }

    @Test
    void aCommandThreadInsideExitIsNotStopped() throws Exception {
        List<String> ran = new ArrayList<>();
        run.takePart();
        run.newScope().add(() -> ran.add("cleanup"));
        Thread command = commandWith(StopHookTest::exitFrames);

        join(daemon(new StopHook(command, kernel, run, () -> Duration.ofSeconds(LONG_LIMIT))));

        assertFalse(run.isRequested());
        assertFalse(kernel.isRequested());
        assertTrue(ran.isEmpty());
    }

    @Test
    void itReturnsWhenTheCommandExitsWhileItWaits() throws Exception {
        AtomicBoolean exiting = new AtomicBoolean();
        run.takePart();
        Thread command = commandWith(
                () -> exiting.get() ? exitFrames() : new StackTraceElement[0]);
        Thread hook = daemon(new StopHook(command, kernel, run,
                () -> Duration.ofSeconds(LONG_LIMIT)));
        awaitWaiting(hook);

        exiting.set(true);

        join(hook);
    }

    @Test
    void onlyRuntimeExitCountsAsExiting() {
        assertTrue(StopHook.isExiting(exitFrames()));
        assertFalse(StopHook.isExiting(new StackTraceElement[] {
            new StackTraceElement("java.lang.Runtime", "halt", null, 1),
            new StackTraceElement("java.lang.System", "exit", null, 1),
            new StackTraceElement("app.Runtime", "exit", null, 1),
        }));
        assertFalse(StopHook.isExiting(new StackTraceElement[0]));
    }

    @Test
    void addIsFalseWhenTheHookCannotBeAddedAndRemoveStaysQuiet() {
        StopHook hook = new StopHook(Thread.currentThread(), kernel, run,
                () -> Duration.ofSeconds(LONG_LIMIT),
                thread -> {
                    throw new IllegalStateException();
                },
                thread -> {
                    throw new IllegalStateException();
                });

        assertFalse(hook.add());
        hook.remove();
    }

    @Test
    void theThreadThatWasAddedIsTheOneRemoved() {
        List<Thread> added = new ArrayList<>();
        List<Thread> removed = new ArrayList<>();
        StopHook hook = new StopHook(Thread.currentThread(), kernel, run,
                () -> Duration.ofSeconds(LONG_LIMIT),
                added::add, removed::add);

        assertTrue(hook.add());
        hook.remove();

        assertEquals(1, added.size());
        assertEquals(1, removed.size());
        assertSame(added.get(0), removed.get(0));
    }

    private StopHook hook(int limitSeconds) {
        return new StopHook(Thread.currentThread(), kernel, run,
                () -> Duration.ofSeconds(limitSeconds));
    }

    private static StackTraceElement[] exitFrames() {
        return new StackTraceElement[] {
            new StackTraceElement("java.lang.Runtime", "exit", "Runtime.java", 1)
        };
    }

    // A thread that only reports frames: a real exit would end the test process.
    private static Thread commandWith(Supplier<StackTraceElement[]> frames) {
        return new Thread() {
            @Override
            public StackTraceElement[] getStackTrace() {
                return frames.get();
            }
        };
    }

    private static Thread daemon(Runnable body) {
        Thread thread = new Thread(body);
        thread.setDaemon(true);
        thread.start();
        return thread;
    }

    private static void awaitWaiting(Thread thread) {
        long start = System.nanoTime();
        while (thread.getState() != Thread.State.TIMED_WAITING) {
            assertTrue(System.nanoTime() - start < TimeUnit.SECONDS.toNanos(GUARD_SECONDS),
                    "the thread never waited");
            Thread.onSpinWait();
        }
    }

    private static void await(CountDownLatch latch) {
        try {
            assertTrue(latch.await(GUARD_SECONDS, TimeUnit.SECONDS), "the latch stayed closed");
        } catch (InterruptedException e) {
            throw new AssertionError(e);
        }
    }

    private static void join(Thread thread) throws InterruptedException {
        thread.join(TimeUnit.SECONDS.toMillis(GUARD_SECONDS));
        assertFalse(thread.isAlive(), "the thread did not end");
    }
}
