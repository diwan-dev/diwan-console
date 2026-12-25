// --- about start ---
// desc: Tests that start steps run once, that callers wait, and that a failure is final.
// outline: BootstrapTest, thrownBy, startTogether, awaitWaiting, await, join, sneakyThrow
// --- about end ---
package org.aristonis.diwan.console.internal.kernel;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTimeoutPreemptively;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Duration;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import org.aristonis.diwan.console.StartStep;
import org.aristonis.diwan.console.exception.DiwanConsoleCommandFailedException;
import org.aristonis.diwan.console.exception.DiwanConsoleReentrantBootstrapException;
import org.aristonis.diwan.contracts.error.DiwanException;
import org.junit.jupiter.api.Test;

class BootstrapTest {

    private static final int CALLERS = 10;
    private static final long LIMIT_SECONDS = 10;

    @Test
    void theStepsRunInOrderOncePerObject() {
        List<String> ran = new ArrayList<>();
        List<StartStep> steps = Arrays.asList(() -> ran.add("first"), () -> ran.add("second"));
        Bootstrap bootstrap = new Bootstrap(steps);

        bootstrap.run();
        bootstrap.run();

        assertEquals(Arrays.asList("first", "second"), ran);
        new Bootstrap(steps).run();
        assertEquals(Arrays.asList("first", "second", "first", "second"), ran);
    }

    @Test
    void aLaterChangeOfTheGivenListIsNotSeen() {
        List<String> ran = new ArrayList<>();
        List<StartStep> steps = new ArrayList<>();
        steps.add(() -> ran.add("given"));
        Bootstrap bootstrap = new Bootstrap(steps);
        steps.set(0, () -> ran.add("replaced"));
        steps.add(() -> ran.add("added"));

        bootstrap.run();

        assertEquals(Collections.singletonList("given"), ran);
    }

    @Test
    void tenThreadsRunTheStepOnceAndNoneReturnsBeforeItEnded() throws Exception {
        AtomicInteger runs = new AtomicInteger();
        AtomicBoolean ended = new AtomicBoolean();
        CountDownLatch release = new CountDownLatch(1);
        Bootstrap bootstrap = new Bootstrap(Collections.singletonList(() -> {
            runs.incrementAndGet();
            await(release);
            ended.set(true);
        }));
        List<Boolean> endedOnReturn = Collections.synchronizedList(new ArrayList<>());

        List<Thread> threads = startTogether(() -> {
            bootstrap.run();
            endedOnReturn.add(ended.get());
        });
        awaitWaiting(threads, CALLERS - 1);
        assertTrue(endedOnReturn.isEmpty());
        release.countDown();
        join(threads);

        assertEquals(1, runs.get());
        assertEquals(Collections.nCopies(CALLERS, true), endedOnReturn);
    }

    @Test
    void everyWaitingCallerAndTheRunningThreadGetTheSameError() throws Exception {
        AssertionError error = new AssertionError("start");
        AtomicInteger runs = new AtomicInteger();
        CountDownLatch release = new CountDownLatch(1);
        Bootstrap bootstrap = new Bootstrap(Collections.singletonList(() -> {
            runs.incrementAndGet();
            await(release);
            throw error;
        }));
        List<Throwable> first = Collections.synchronizedList(new ArrayList<>());
        List<Throwable> later = Collections.synchronizedList(new ArrayList<>());

        List<Thread> threads = startTogether(() -> {
            first.add(thrownBy(bootstrap));
            later.add(thrownBy(bootstrap));
        });
        awaitWaiting(threads, CALLERS - 1);
        release.countDown();
        join(threads);

        assertEquals(1, runs.get());
        assertEquals(Collections.nCopies(CALLERS, error), first);
        assertEquals(Collections.nCopies(CALLERS, error), later);
        assertEquals(0, error.getSuppressed().length);
    }

    @Test
    void aCodedFailureReachesEveryCallAsTheSameObject() {
        DiwanException coded = new DiwanConsoleCommandFailedException("x", "stopped");
        AtomicInteger runs = new AtomicInteger();
        Bootstrap bootstrap = new Bootstrap(Collections.singletonList(() -> {
            runs.incrementAndGet();
            throw coded;
        }));

        assertSame(coded, thrownBy(bootstrap));
        assertSame(coded, thrownBy(bootstrap));
        assertEquals(1, runs.get());
        assertNull(coded.getCause());
        assertEquals(0, coded.getSuppressed().length);
    }

    @Test
    void aForeignFailureReachesEveryCallInANewWrapper() {
        IllegalStateException cause = new IllegalStateException("zqxsecret");
        AtomicInteger runs = new AtomicInteger();
        Bootstrap bootstrap = new Bootstrap(Collections.singletonList(() -> {
            runs.incrementAndGet();
            throw cause;
        }));

        Throwable first = thrownBy(bootstrap);
        Throwable second = thrownBy(bootstrap);

        assertNotSame(first, second);
        assertSame(cause, first.getCause());
        assertSame(cause, second.getCause());
        assertEquals(1, runs.get());
        assertEquals(0, cause.getSuppressed().length);
        assertFalse(Thread.currentThread().isInterrupted());
    }

    @Test
    void aStepAfterAFailedOneNeverRuns() {
        AtomicInteger later = new AtomicInteger();
        Bootstrap bootstrap = new Bootstrap(Arrays.asList(
                () -> {
                    throw new IllegalStateException();
                },
                later::incrementAndGet));

        thrownBy(bootstrap);
        thrownBy(bootstrap);

        assertEquals(0, later.get());
    }

    @Test
    void aStepThatCallsItsOwnStartIsRefusedWithoutWaiting() {
        AtomicInteger runs = new AtomicInteger();
        Bootstrap[] self = new Bootstrap[1];
        self[0] = new Bootstrap(Collections.singletonList(() -> {
            runs.incrementAndGet();
            self[0].run();
        }));

        assertTimeoutPreemptively(Duration.ofSeconds(LIMIT_SECONDS), () -> {
            Throwable first = assertThrows(
                    DiwanConsoleReentrantBootstrapException.class, self[0]::run);
            assertSame(first, thrownBy(self[0]));
        });

        assertEquals(1, runs.get());
    }

    @Test
    void aStepThatHandlesTheRefusalStillMakesTheStartReady() {
        List<Throwable> refused = new ArrayList<>();
        Bootstrap[] self = new Bootstrap[1];
        self[0] = new Bootstrap(Collections.singletonList(() -> refused.add(thrownBy(self[0]))));

        assertTimeoutPreemptively(Duration.ofSeconds(LIMIT_SECONDS), () -> {
            self[0].run();
            self[0].run();
        });

        assertEquals(1, refused.size());
        assertTrue(refused.get(0) instanceof DiwanConsoleReentrantBootstrapException);
    }

    @Test
    void everyCallerOfAnInterruptedStartGetsTheInterruptFlag() throws Exception {
        InterruptedException cause = new InterruptedException();
        Bootstrap bootstrap = new Bootstrap(Collections.singletonList(
                () -> BootstrapTest.<RuntimeException>sneakyThrow(cause)));
        List<Boolean> flags = Collections.synchronizedList(new ArrayList<>());
        Runnable caller = () -> {
            assertSame(cause, thrownBy(bootstrap).getCause());
            flags.add(Thread.interrupted());
        };

        Thread first = new Thread(() -> {
            caller.run();
            caller.run();
        });
        first.start();
        join(Collections.singletonList(first));
        Thread other = new Thread(caller);
        other.start();
        join(Collections.singletonList(other));

        assertEquals(Arrays.asList(true, true, true), flags);
    }

    private static Throwable thrownBy(Bootstrap bootstrap) {
        return assertThrows(Throwable.class, bootstrap::run);
    }

    private static List<Thread> startTogether(Runnable body) {
        CyclicBarrier barrier = new CyclicBarrier(CALLERS);
        List<Thread> threads = new ArrayList<>();
        for (int i = 0; i < CALLERS; i++) {
            Thread thread = new Thread(() -> {
                try {
                    barrier.await(LIMIT_SECONDS, TimeUnit.SECONDS);
                } catch (Exception failure) {
                    throw new IllegalStateException(failure);
                }
                body.run();
            });
            thread.setDaemon(true);
            thread.start();
            threads.add(thread);
        }
        return threads;
    }

    // A thread parked on the lock is WAITING. The barrier and the latch wait with a limit, which
    // shows as TIMED_WAITING, so the count cannot include a thread that has not reached the lock.
    private static void awaitWaiting(List<Thread> threads, int expected) {
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(LIMIT_SECONDS);
        while (threads.stream().filter(t -> t.getState() == Thread.State.WAITING).count()
                < expected) {
            assertTrue(System.nanoTime() < deadline, "the callers did not all wait");
            Thread.yield();
        }
    }

    private static void await(CountDownLatch latch) {
        try {
            assertTrue(latch.await(LIMIT_SECONDS, TimeUnit.SECONDS), "never released");
        } catch (InterruptedException interrupted) {
            throw new IllegalStateException(interrupted);
        }
    }

    private static void join(List<Thread> threads) throws InterruptedException {
        for (Thread thread : threads) {
            thread.join(TimeUnit.SECONDS.toMillis(LIMIT_SECONDS));
            assertFalse(thread.isAlive(), "a caller did not return");
        }
    }

    @SuppressWarnings("unchecked")
    private static <T extends Throwable> void sneakyThrow(Throwable failure) throws T {
        throw (T) failure;
    }
}
