// --- about start ---
// desc: Tests the stop of one run: cleanup order and scopes, the waits and the open question.
// outline: RunStopTest, noting, keep, assertLetsTheJobGo, daemon, awaitWaiting, await, join,
//   Kept
// --- about end ---
package org.aristonis.diwan.console.internal.stop;

import static org.aristonis.diwan.console.internal.GcChecks.assertCollected;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.ref.Reference;
import java.lang.ref.WeakReference;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;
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

    @Test
    void aHandleTakesBackItsOwnRegistrationOfARunnableRegisteredTwice() {
        Runnable twice = noting(1);
        RunStop.Scope scope = run.newScope();
        Runnable first = scope.add(twice);
        scope.add(noting(2));
        scope.add(twice);

        first.run();
        run.request();

        assertEquals(List.of(1, 2), ran);
    }

    @Test
    void anOlderCleanupRemovedWhileTheNewestRunsNeverRuns() throws Exception {
        CountDownLatch inside = new CountDownLatch(1);
        CountDownLatch release = new CountDownLatch(1);
        RunStop.Scope scope = run.newScope();
        scope.add(noting(1));
        Runnable older = scope.add(noting(2));
        scope.add(() -> {
            inside.countDown();
            await(release);
        });
        Thread drainer = daemon(run::request);
        await(inside);

        older.run();
        release.countDown();

        join(drainer);
        assertEquals(List.of(1), ran);
    }

    @Test
    void aCleanupOfAClosedLevelCanStillBeRemovedAfterTheStop() throws Exception {
        CountDownLatch inside = new CountDownLatch(1);
        CountDownLatch release = new CountDownLatch(1);
        run.newScope().add(noting(1));
        RunStop.Scope level = run.newScope();
        Runnable older = level.add(noting(2));
        run.newScope().add(() -> {
            inside.countDown();
            await(release);
        });
        Thread drainer = daemon(run::request);
        await(inside);

        level.close();
        older.run();
        release.countDown();

        join(drainer);
        assertEquals(List.of(1), ran);
    }

    @Test
    void removingTheRunningCleanupDoesNotWaitForIt() throws Exception {
        CountDownLatch inside = new CountDownLatch(1);
        CountDownLatch release = new CountDownLatch(1);
        Runnable running = run.newScope().add(() -> {
            inside.countDown();
            await(release);
            ran.add(1);
        });
        Thread drainer = daemon(run::request);
        await(inside);

        running.run();

        assertTrue(ran.isEmpty());
        release.countDown();
        join(drainer);
        assertEquals(List.of(1), ran);
    }

    @Test
    void aCleanupCanRemoveItself() throws Exception {
        AtomicReference<Runnable> handle = new AtomicReference<>();
        handle.set(run.newScope().add(() -> {
            handle.get().run();
            ran.add(1);
        }));
        Thread drainer = daemon(run::request);
        join(drainer);

        run.done();

        assertTrue(run.awaitEnd(0));
        assertEquals(List.of(1), ran);
        assertTrue(failures.isEmpty());
    }

    @Test
    void removingTwiceLeavesTheOtherRegistrationOfTheSameRunnable() {
        Runnable twice = noting(1);
        RunStop.Scope scope = run.newScope();
        Runnable first = scope.add(twice);
        scope.add(twice);

        first.run();
        first.run();
        run.request();

        assertEquals(List.of(1), ran);
    }

    @Test
    void removingACleanupThatRanDoesNothing() throws Exception {
        CountDownLatch inside = new CountDownLatch(1);
        CountDownLatch release = new CountDownLatch(1);
        run.newScope().add(noting(1));
        RunStop.Scope scope = run.newScope();
        scope.add(() -> {
            inside.countDown();
            await(release);
        });
        Runnable newest = scope.add(noting(2));
        Thread drainer = daemon(run::request);
        await(inside);

        newest.run();
        release.countDown();

        join(drainer);
        assertEquals(List.of(2, 1), ran);
    }

    @Test
    void removingACleanupDroppedByACloseDoesNothing() {
        run.newScope().add(noting(1));
        RunStop.Scope level = run.newScope();
        Runnable dropped = level.add(noting(2));
        level.close();

        dropped.run();
        run.request();

        assertEquals(List.of(1), ran);
    }

    @Test
    void aClosedScopeStillGivesAHandle() {
        run.newScope().add(noting(1));
        RunStop.Scope closed = run.newScope();
        closed.close();

        Runnable handle = closed.add(noting(2));

        assertNotNull(handle);
        handle.run();
        run.request();
        assertEquals(List.of(1), ran);
    }

    @Test
    void theHandleOfACleanupAddedAfterTheStopRemovesNothing() throws Exception {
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

        Runnable late = run.newScope().add(noting(2));
        assertNotNull(late);
        late.run();
        release.countDown();

        join(drainer);
        assertEquals(List.of(2, 1), ran);
    }

    @Test
    void removingTheLastWaitingCleanupWakesTheWaitForTheEnd() throws Exception {
        AtomicBoolean reached = new AtomicBoolean();
        Runnable waiting = run.newScope().add(noting(1));
        run.done();
        run.mark();
        Thread waiter = daemon(() -> {
            try {
                reached.set(run.awaitEnd(TimeUnit.MINUTES.toNanos(1)));
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        });
        awaitWaiting(waiter);
        assertFalse(reached.get());

        Thread remover = daemon(waiting);

        join(remover);
        join(waiter);
        assertTrue(reached.get());
        assertTrue(ran.isEmpty());
    }

    @Test
    void aKeptHandleOfARemovedCleanupHoldsNoJob() {
        Kept kept = keep(run.newScope());

        kept.handle().run();

        assertLetsTheJobGo(kept);
    }

    @Test
    void aKeptHandleOfACleanupThatRanHoldsNoJob() {
        Kept kept = keep(run.newScope());

        run.request();

        assertLetsTheJobGo(kept);
    }

    @Test
    void aKeptHandleOfACleanupDroppedByACloseHoldsNoJob() {
        RunStop.Scope scope = run.newScope();
        Kept kept = keep(scope);

        scope.close();

        assertLetsTheJobGo(kept);
    }

    private Runnable noting(int number) {
        return () -> ran.add(number);
    }

    // Its own method, so that no local variable of a test still holds the job.
    private static Kept keep(RunStop.Scope scope) {
        Object job = new Object();
        Runnable handle = scope.add(job::hashCode);
        return new Kept(handle, new WeakReference<>(job));
    }

    private static void assertLetsTheJobGo(Kept kept) {
        assertCollected(kept.job(), "the handle holds the job");
        // Without this the handle itself may be collected, and the check proves nothing.
        Reference.reachabilityFence(kept.handle());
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

    private record Kept(Runnable handle, WeakReference<Object> job) {
    }
}
