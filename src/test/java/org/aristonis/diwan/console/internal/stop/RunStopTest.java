// --- about start ---
// desc: Tests the stop of one run: cleanup order and scopes, the waits and the open question.
// outline: RunStopTest, noting, daemon, awaitWaiting, await, join
// --- about end ---
package org.aristonis.diwan.console.internal.stop;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import org.junit.jupiter.api.Test;

class RunStopTest {

    private static final long GUARD_SECONDS = 10;
    private static final Duration HUGE = Duration.ofSeconds(Long.MAX_VALUE, 999_999_999);

    private final List<Exception> failures = new ArrayList<>();
    private final List<Integer> ran = new ArrayList<>();
    private final RunStop run = new KernelStop(failures::add).newRun();

    @Test
    void theSecondRegisteredRunsFirstAndEachRunsOnce() {
        RunStop.Scope scope = run.newScope();
        scope.add(noting(1));
        scope.add(noting(2));

        run.request();
        run.request();

        assertEquals(List.of(2, 1), ran);
    }

    @Test
    void oneRunnableRegisteredTwiceRunsTwice() {
        Runnable cleanup = noting(1);
        RunStop.Scope scope = run.newScope();
        scope.add(cleanup);
        scope.add(cleanup);

        run.request();

        assertEquals(List.of(1, 1), ran);
    }

    @Test
    void theOtherRunsWhenTheNewestThrowsAndTheReceiverGetsTheFailure() {
        IllegalStateException failure = new IllegalStateException();
        RunStop.Scope scope = run.newScope();
        scope.add(noting(1));
        scope.add(() -> {
            throw failure;
        });

        run.request();

        assertEquals(List.of(1), ran);
        assertEquals(List.of(failure), failures);
    }

    @Test
    void anInterruptedCleanupKeepsTheInterrupt() {
        run.newScope().add(() -> RunStopTest.<RuntimeException>sneak(new InterruptedException()));

        run.request();

        assertTrue(Thread.interrupted());
        assertEquals(1, failures.size());
    }

    @Test
    void anErrorPassesAfterTheOthersRan() {
        AssertionError error = new AssertionError();
        RunStop.Scope scope = run.newScope();
        scope.add(noting(1));
        scope.add(() -> {
            throw error;
        });

        assertSame(error, assertThrows(AssertionError.class, run::request));

        assertEquals(List.of(1), ran);
        assertTrue(failures.isEmpty());
    }

    @Test
    void theCleanupsOfAScopeClosedWithoutAStopDoNotRun() {
        RunStop.Scope scope = run.newScope();
        scope.add(noting(1));

        scope.close();
        scope.add(noting(2));
        run.request();

        assertTrue(ran.isEmpty());
    }

    @Test
    void closingAfterTheMarkRunsWhatWasNotDrainedOnce() {
        RunStop.Scope scope = run.newScope();
        scope.add(noting(1));
        run.mark();

        scope.close();
        run.drain();

        assertEquals(List.of(1), ran);
    }

    @Test
    void scopesRunInReverseOrderOfAdding() {
        run.newScope().add(noting(1));
        run.newScope().add(noting(2));
        run.newScope().add(noting(3));

        run.request();

        assertEquals(List.of(3, 2, 1), ran);
    }

    @Test
    void aClosedScopeLeavesTheOthersInTheirOrder() {
        run.newScope().add(noting(1));
        run.newScope().add(noting(2));
        RunStop.Scope third = run.newScope();
        third.add(noting(3));

        third.close();
        run.newScope().add(noting(4));
        run.request();

        assertEquals(List.of(4, 2, 1), ran);
    }

    @Test
    void aCleanupAddedAfterARequestRunsAtOnceOnTheCallersThread() {
        run.request();
        List<Thread> threads = new ArrayList<>();
        RunStop.Scope scope = run.newScope();
        scope.close();

        scope.add(() -> threads.add(Thread.currentThread()));

        assertEquals(List.of(Thread.currentThread()), threads);
    }

    @Test
    void aSecondDrainerReturnsAtOnceAndRemovesNothing() throws Exception {
        CountDownLatch inside = new CountDownLatch(1);
        CountDownLatch release = new CountDownLatch(1);
        RunStop.Scope scope = run.newScope();
        scope.add(noting(1));
        scope.add(() -> {
            inside.countDown();
            await(release);
        });
        Thread drainer = daemon(run::request);
        await(inside);

        run.request();
        scope.close();

        assertTrue(ran.isEmpty());
        release.countDown();
        join(drainer);
        assertEquals(List.of(1), ran);
    }

    @Test
    void aWaitReturnsAtOnceWhenTheStopIsRequested() throws Exception {
        AtomicBoolean stopped = new AtomicBoolean();
        Thread waiter = daemon(() -> {
            try {
                stopped.set(run.await(Duration.ofMinutes(1)));
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        });
        awaitWaiting(waiter);

        run.mark();

        join(waiter);
        assertTrue(stopped.get());
    }

    @Test
    void theLongestPossibleWaitThrowsNothing() throws Exception {
        run.mark();

        assertTrue(run.await(HUGE));
    }

    @Test
    void theLongestPossibleWaitStillWaits() throws Exception {
        AtomicBoolean stopped = new AtomicBoolean();
        Thread waiter = daemon(() -> {
            try {
                stopped.set(run.await(HUGE));
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        });
        awaitWaiting(waiter);

        run.mark();

        join(waiter);
        assertTrue(stopped.get());
    }

    @Test
    void zeroAndNegativeWaitsReturnAtOnce() throws Exception {
        assertFalse(run.await(Duration.ZERO));
        assertFalse(run.await(Duration.ofSeconds(Long.MIN_VALUE)));

        run.mark();

        assertTrue(run.await(Duration.ZERO));
    }

    @Test
    void anInterruptedWaitThrows() {
        Thread.currentThread().interrupt();

        assertThrows(InterruptedException.class, () -> run.await(Duration.ofMinutes(1)));

        assertFalse(Thread.interrupted());
    }

    @Test
    void noQuestionOpensAfterTheMark() throws Exception {
        assertTrue(run.openQuestion());
        run.closeQuestion();

        run.mark();

        assertFalse(run.openQuestion());
        assertFalse(run.awaitEnd(0));
    }

    @Test
    void theEndIsReachedWhileAQuestionIsOpenOrAfterTheRunIsDone() throws Exception {
        assertFalse(run.awaitEnd(0));
        run.openQuestion();
        assertTrue(run.awaitEnd(0));
        run.closeQuestion();
        assertFalse(run.awaitEnd(0));

        run.done();

        assertTrue(run.awaitEnd(0));
    }

    @Test
    void aPendingCleanupKeepsTheEndAway() throws Exception {
        RunStop.Scope scope = run.newScope();
        scope.add(noting(1));
        run.done();
        run.mark();

        assertFalse(run.awaitEnd(0));
        run.drain();

        assertTrue(run.awaitEnd(0));
    }

    @Test
    void aCleanupAddedAfterTheStopAndStillRunningKeepsTheEndAway() throws Exception {
        CountDownLatch inside = new CountDownLatch(1);
        CountDownLatch release = new CountDownLatch(1);
        AtomicBoolean reached = new AtomicBoolean();
        run.done();
        run.mark();
        Thread adder = daemon(() -> run.newScope().add(() -> {
            inside.countDown();
            await(release);
        }));
        await(inside);
        Thread waiter = daemon(() -> {
            try {
                reached.set(run.awaitEnd(TimeUnit.MINUTES.toNanos(1)));
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        });
        awaitWaiting(waiter);
        assertFalse(reached.get());

        release.countDown();

        join(adder);
        join(waiter);
        assertTrue(reached.get());
    }

    @Test
    void theMarksOfTheRunAreOffUntilSet() {
        assertFalse(run.isTakingPart());
        assertFalse(run.isInEndSteps());

        run.takePart();
        run.endStepsStarted();

        assertTrue(run.isTakingPart());
        assertTrue(run.isInEndSteps());
    }

    private Runnable noting(int number) {
        return () -> ran.add(number);
    }

    @SuppressWarnings("unchecked")
    private static <T extends Throwable> void sneak(Throwable thrown) throws T {
        throw (T) thrown;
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
