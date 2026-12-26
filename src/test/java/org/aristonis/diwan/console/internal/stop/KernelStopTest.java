// --- about start ---
// desc: Tests the stop of a kernel: which runs a request reaches and how their cleanups run.
// outline: KernelStopTest, waiter, awaitWaiting, join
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
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;

class KernelStopTest {

    private static final long GUARD_SECONDS = 10;

    private final List<Exception> failures = new ArrayList<>();
    private final KernelStop kernel = new KernelStop(failures::add);

    @Test
    void aRequestRunsTheCleanupsOfEveryLiveRun() {
        List<String> ran = new ArrayList<>();
        kernel.newRun().newScope().add(() -> ran.add("first"));
        kernel.newRun().newScope().add(() -> ran.add("second"));

        kernel.request();

        assertEquals(List.of("first", "second"), ran);
        assertTrue(kernel.isRequested());
    }

    @Test
    void markRequestsEveryRunAndRunsNoCleanup() {
        AtomicInteger ran = new AtomicInteger();
        RunStop run = kernel.newRun();
        run.newScope().add(ran::incrementAndGet);

        kernel.mark();

        assertTrue(run.isRequested());
        assertEquals(0, ran.get());
        kernel.runCleanups();
        assertEquals(1, ran.get());
    }

    @Test
    void aReleasedRunIsNotReached() {
        AtomicInteger ran = new AtomicInteger();
        RunStop run = kernel.newRun();
        run.newScope().add(ran::incrementAndGet);

        kernel.release(run);
        kernel.request();

        assertFalse(run.isRequested());
        assertEquals(0, ran.get());
    }

    @Test
    void aLaterRunIsRequestedFromItsStart() {
        kernel.request();

        assertTrue(kernel.newRun().isRequested());
    }

    @Test
    void aRequestOnOneKernelLeavesTheWaiterOfTheOtherWaiting() throws Exception {
        KernelStop other = new KernelStop(failures::add);
        AtomicBoolean stopped = new AtomicBoolean();
        AtomicBoolean otherStopped = new AtomicBoolean();
        Thread waiter = waiter(kernel.newRun(), stopped);
        Thread otherWaiter = waiter(other.newRun(), otherStopped);
        awaitWaiting(waiter);
        awaitWaiting(otherWaiter);

        kernel.request();

        join(waiter);
        assertTrue(stopped.get());
        assertFalse(other.isRequested());
        awaitWaiting(otherWaiter);
        assertFalse(otherStopped.get());
        other.request();
        join(otherWaiter);
    }

    @Test
    void twoThreadsWhoseCleanupsRequestAgainBothEnd() throws Exception {
        CountDownLatch bothInside = new CountDownLatch(2);
        AtomicInteger ended = new AtomicInteger();
        RunStop first = kernel.newRun();
        RunStop second = kernel.newRun();
        for (RunStop run : List.of(first, second)) {
            run.newScope().add(() -> {
                bothInside.countDown();
                try {
                    if (bothInside.await(GUARD_SECONDS, TimeUnit.SECONDS)) {
                        kernel.request();
                        ended.incrementAndGet();
                    }
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                }
            });
        }
        kernel.mark();
        Thread one = new Thread(first::drain);
        Thread two = new Thread(second::drain);
        one.setDaemon(true);
        two.setDaemon(true);

        one.start();
        two.start();

        join(one);
        join(two);
        assertEquals(2, ended.get());
    }

    @Test
    void anErrorInOneRunPassesAfterTheOtherRunWasDrained() {
        AssertionError error = new AssertionError();
        AtomicInteger ran = new AtomicInteger();
        kernel.newRun().newScope().add(() -> {
            throw error;
        });
        kernel.newRun().newScope().add(ran::incrementAndGet);

        assertSame(error, assertThrows(AssertionError.class, kernel::request));

        assertEquals(1, ran.get());
    }

    private static Thread waiter(RunStop run, AtomicBoolean stopped) {
        Thread waiter = new Thread(() -> {
            try {
                stopped.set(run.await(Duration.ofMinutes(1)));
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        });
        waiter.setDaemon(true);
        waiter.start();
        return waiter;
    }

    private static void awaitWaiting(Thread thread) {
        long start = System.nanoTime();
        while (thread.getState() != Thread.State.TIMED_WAITING) {
            assertTrue(System.nanoTime() - start < TimeUnit.SECONDS.toNanos(GUARD_SECONDS),
                    "the thread never waited");
            Thread.onSpinWait();
        }
    }

    private static void join(Thread thread) throws InterruptedException {
        thread.join(TimeUnit.SECONDS.toMillis(GUARD_SECONDS));
        assertFalse(thread.isAlive(), "the thread did not end");
    }
}
