// --- about start ---
// desc: Tests the stop of a run as a command body sees it: the stop methods, the cleanups and
//   their registrations.
// outline: CommandRunStopTest, stoppable, runJobs, registeredFor, Job
// --- about end ---
package org.aristonis.diwan.console;

import static org.aristonis.diwan.console.CommandRunTest.nesting;
import static org.aristonis.diwan.console.internal.GcChecks.assertCollected;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.PrintWriter;
import java.io.StringWriter;
import java.lang.ref.Reference;
import java.lang.ref.WeakReference;
import java.time.Duration;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Deque;
import java.util.HashMap;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Consumer;
import java.util.function.Supplier;
import org.aristonis.diwan.console.input.Input;
import org.aristonis.diwan.console.internal.run.CommandAccess;
import org.aristonis.diwan.console.internal.run.CommandRunner;
import org.aristonis.diwan.console.internal.run.RunContext;
import org.aristonis.diwan.console.internal.run.RunFrame;
import org.aristonis.diwan.console.internal.run.TestRuns;
import org.aristonis.diwan.console.internal.stop.RunStop;
import org.aristonis.diwan.console.internal.token.InputValues;
import org.junit.jupiter.api.Test;

class CommandRunStopTest {

    private static final int TIMEOUT_SECONDS = 10;

    private final PrintWriter output = new PrintWriter(new StringWriter());
    private final PrintWriter errors = new PrintWriter(new StringWriter());

    @Test
    void stylingAndAskingDoNotMakeTheRunTakePartInTheStop() {
        RunStop stop = TestRuns.stop();
        CommandRun run = stoppable(stop);

        run.styled();
        run.ask();

        assertFalse(stop.isTakingPart());
    }

    @Test
    void eachStopMethodMakesTheRunTakePart() throws Exception {
        RunStop asked = TestRuns.stop();
        RunStop waited = TestRuns.stop();
        RunStop registered = TestRuns.stop();

        stoppable(asked).isStopRequested();
        stoppable(waited).awaitStop(Duration.ZERO);
        stoppable(registered).onStop(() -> { });

        assertTrue(asked.isTakingPart());
        assertTrue(waited.isTakingPart());
        assertTrue(registered.isTakingPart());
    }

    @Test
    void theStopMethodsSeeARequestedStop() throws Exception {
        RunStop stop = TestRuns.stop();
        CommandRun run = stoppable(stop);
        assertFalse(run.isStopRequested());
        assertFalse(run.awaitStop(Duration.ZERO));

        stop.request();

        assertTrue(run.isStopRequested());
        assertTrue(run.awaitStop(Duration.ofSeconds(TIMEOUT_SECONDS)));
    }

    @Test
    void cleanupsRunNewestFirstAndOneRegisteredAfterTheStopRunsAtOnce() {
        RunStop stop = TestRuns.stop();
        CommandRun run = stoppable(stop);
        List<String> ran = new ArrayList<>();
        run.onStop(() -> ran.add("first"));
        run.onStop(() -> ran.add("second"));

        stop.request();
        run.onStop(() -> ran.add("late"));

        assertEquals(Arrays.asList("second", "first", "late"), ran);
    }

    @Test
    void theStopMethodsRefuseNull() {
        CommandRun run = stoppable(TestRuns.stop());

        assertThrows(NullPointerException.class, () -> run.awaitStop(null));
        assertThrows(NullPointerException.class, () -> run.onStop(null));
    }

    @Test
    void aStopDuringACalledCommandReachesBothCleanupsOnce() throws Exception {
        List<String> ran = new ArrayList<>();
        AtomicBoolean seen = new AtomicBoolean();
        RunStop stop = TestRuns.stop();
        Command inner = Command.of(CommandSpec.of("cache:clear"), run -> {
            run.onStop(() -> ran.add("inner"));
            stop.request();
            seen.set(run.isStopRequested());
            return 0;
        });
        Command outer = Command.of(CommandSpec.of("deploy"), run -> {
            run.onStop(() -> ran.add("outer"));
            return run.call("cache:clear");
        });
        RunContext context = new RunContext(
                RunFrame.plain(output, errors, Verbosity.NORMAL, stop), nesting(inner));

        CommandRunner.run(outer, Collections.<String>emptyList(), context);

        assertTrue(seen.get());
        assertEquals(Arrays.asList("inner", "outer"), ran);
    }

    @Test
    void aRemovedRegistrationTakesBackOnlyItsOwnCleanup() {
        RunStop stop = TestRuns.stop();
        CommandRun run = stoppable(stop);
        AtomicInteger runs = new AtomicInteger();
        Runnable twice = runs::incrementAndGet;
        Registration first = run.onStop(twice);
        run.onStop(twice);

        first.remove();
        stop.request();

        assertEquals(1, runs.get());
    }

    @Test
    void aLoopThatRemovesEachCleanupClosesEachJobOnce() {
        RunStop stop = TestRuns.stop();
        CommandRun run = stoppable(stop);
        AtomicInteger before = new AtomicInteger();
        run.onStop(before::incrementAndGet);
        List<Job> jobs = Arrays.asList(new Job(), new Job(), new Job());
        Deque<Job> queue = new ArrayDeque<>(jobs);

        runJobs(run, queue::poll, job -> { });
        stop.request();

        for (Job job : jobs) {
            assertEquals(1, job.closed);
        }
        assertEquals(1, before.get());
    }

    @Test
    void aJobWhoseWorkThrowsIsClosedOnce() {
        RunStop stop = TestRuns.stop();
        CommandRun run = stoppable(stop);
        Job job = new Job();
        IllegalStateException failure = new IllegalStateException();

        assertSame(failure, assertThrows(IllegalStateException.class,
                () -> runJobs(run, () -> job, taken -> {
                    throw failure;
                })));
        stop.request();

        assertEquals(1, job.closed);
    }

    @Test
    void aStopBeforeTheRegistrationClosesTheJobAndItsWorkNeverRuns() {
        RunStop stop = TestRuns.stop();
        CommandRun run = stoppable(stop);
        Job job = new Job();
        List<Job> worked = new ArrayList<>();

        runJobs(run, () -> {
            stop.request();
            return job;
        }, worked::add);

        assertTrue(worked.isEmpty());
        // Once by the cleanup that ran at once, once by the loop.
        assertEquals(2, job.closed);
    }

    @Test
    void aKeptRegistrationOfARemovedCleanupHoldsNoJob() {
        CommandRun run = stoppable(TestRuns.stop());
        AtomicReference<WeakReference<Job>> job = new AtomicReference<>();
        Registration kept = registeredFor(run, job);

        kept.remove();
        assertCollected(job.get(), "the registration holds the job");
        // Without this the registration may be collected, and the check proves nothing.
        Reference.reachabilityFence(kept);
    }

    @Test
    void removingTheLastCleanupKeepsTheRunTakingPart() {
        RunStop stop = TestRuns.stop();

        stoppable(stop).onStop(() -> { }).remove();

        assertTrue(stop.isTakingPart());
    }

    private CommandRun stoppable(RunStop stop) {
        // Making a command installs the way to a new run.
        Command.of(CommandSpec.of("migrate"), run -> 0);
        return CommandAccess.newRun("migrate", Collections.<String>emptyList(),
                new InputValues(new HashMap<Input<?>, Object>()),
                new RunContext(
                        RunFrame.plain(output, errors, Verbosity.NORMAL, stop), nesting()));
    }

    /** The job loop that the documentation of {@code onStop} shows; no next job ends it. */
    private static void runJobs(CommandRun run, Supplier<Job> jobs, Consumer<Job> work) {
        while (!run.isStopRequested()) {
            try (Job job = jobs.get()) {
                if (job == null) {
                    return;
                }
                Registration cleanup = run.onStop(job::close);
                try {
                    if (!run.isStopRequested()) {
                        work.accept(job);
                    }
                } finally {
                    cleanup.remove();
                }
            }
        }
    }

    // Its own method, so that no local variable of the test still holds the job.
    private static Registration registeredFor(
            CommandRun run, AtomicReference<WeakReference<Job>> seen) {
        Job job = new Job();
        seen.set(new WeakReference<>(job));
        return run.onStop(job::close);
    }

    private static final class Job implements AutoCloseable {

        private int closed;

        @Override
        public void close() {
            closed++;
        }
    }
}
