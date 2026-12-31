// --- about start ---
// desc: Tests what kill does to a program behind the one line in main: how long it waits, what
//   still runs and the status of the process.
// outline: ConsoleMainStopProcessTest, Ended, killWhenReady
// --- about end ---
package org.aristonis.diwan.console;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledOnOs;
import org.junit.jupiter.api.condition.OS;

// SIGTERM only: a parent of the tests may ignore SIGINT, and the child would inherit that.
@EnabledOnOs(OS.LINUX)
class ConsoleMainStopProcessTest {

    private static final int KILLED_STATUS = 143;
    private static final Duration AT_ONCE = Duration.ofSeconds(2);
    private static final Duration WITHIN_DEFAULT_LIMIT = Duration.ofSeconds(10);
    private static final Duration NOT_BEFORE_ONE_SECOND_LIMIT = Duration.ofMillis(900);
    private static final Map<String, String> ONE_SECOND_LIMIT =
            Map.of("CONSOLE_STOP_TIMEOUT", "1");

    private static final class Ended {

        private final int status;
        private final Duration took;
        private final List<String> lines;

        private Ended(int status, Duration took, List<String> lines) {
            this.status = status;
            this.took = took;
            this.lines = lines;
        }

        private void assertKilledWithin(Duration limit) {
            assertEquals(KILLED_STATUS, status, lines.toString());
            assertTrue(took.compareTo(limit) <= 0, "took " + took + " " + lines);
        }

        private void assertWaitedForTheOneSecondLimit() {
            assertKilledWithin(AT_ONCE);
            assertTrue(took.compareTo(NOT_BEFORE_ONE_SECOND_LIMIT) >= 0, "took " + took);
        }
    }

    private static Ended killWhenReady(String scenario, Map<String, String> environment)
            throws IOException, InterruptedException {
        try (ChildJvm child = ChildJvm.start(
                MainChild.class, List.of(), List.of(scenario), environment)) {
            child.awaitLine(MainChild.READY);
            long start = System.nanoTime();
            child.kill();
            int status = child.awaitExit();
            Duration took = Duration.ofNanos(System.nanoTime() - start);
            return new Ended(status, took,
                    child.output().lines().collect(Collectors.toList()));
        }
    }

    @Test
    void aCommandWithoutStopMethodsIsEndedAtOnceWithoutItsEndSteps() throws Exception {
        Ended ended = killWhenReady("loopWithoutStop", Map.of());

        ended.assertKilledWithin(AT_ONCE);
        assertEquals(List.of("READY"), ended.lines);
    }

    @Test
    void aCommandThatChecksForTheStopEndsWithItsEndStepsAndOtherHooksRun() throws Exception {
        Ended ended = killWhenReady("loopWithCheck", Map.of());

        ended.assertKilledWithin(WITHIN_DEFAULT_LIMIT);
        assertTrue(ended.lines.contains("end 0"), ended.lines.toString());
        assertTrue(ended.lines.contains("app hook"), ended.lines.toString());
    }

    @Test
    void endStepsThatRunWhenKillArrivesGetTimeAlsoWithoutStopMethods() throws Exception {
        Ended ended = killWhenReady("slowEndStep", Map.of());

        ended.assertKilledWithin(WITHIN_DEFAULT_LIMIT);
        assertEquals(List.of(MainChild.READY, MainChild.END_STEP_DONE), ended.lines);
    }

    @Test
    void aCommandThatIgnoresTheStopIsEndedAtTheLimit() throws Exception {
        Ended ended = killWhenReady("ignoresStop", ONE_SECOND_LIMIT);

        ended.assertWaitedForTheOneSecondLimit();
        assertEquals(List.of("READY"), ended.lines);
    }

    @Test
    void aCleanupThatBlocksForEverIsCutAtTheLimit() throws Exception {
        Ended ended = killWhenReady("blockingCleanup", ONE_SECOND_LIMIT);

        ended.assertWaitedForTheOneSecondLimit();
        assertTrue(ended.lines.contains("cleanup"), ended.lines.toString());
    }

    @Test
    void aHookWithoutStopMethodsDoesNotMakeKillWaitAndItsFinallyIsNotRun() throws Exception {
        Ended ended = killWhenReady("aroundWithFinally", Map.of());

        ended.assertKilledWithin(AT_ONCE);
        assertEquals(List.of(MainChild.HOOK_ENTERED, MainChild.READY), ended.lines);
    }

    @Test
    void theCleanupOfAHookRunsAndKillWaitsForTheCommandUpToTheLimit() throws Exception {
        Ended ended = killWhenReady("aroundWithCleanup", ONE_SECOND_LIMIT);

        ended.assertWaitedForTheOneSecondLimit();
        assertTrue(ended.lines.contains(MainChild.HOOK_CLEANUP), ended.lines.toString());
    }

    @Test
    void anOpenQuestionIsNotWaitedForAndItsCleanupRuns() throws Exception {
        Ended ended = killWhenReady("openQuestion", Map.of());

        ended.assertKilledWithin(AT_ONCE);
        assertEquals(List.of("READY", "cleanup"), ended.lines);
    }

    @Test
    void anExitAfterTheStopWasSeenDoesNotWaitForTheLimit() throws Exception {
        Ended ended = killWhenReady("exitAfterStop", Map.of());

        ended.assertKilledWithin(WITHIN_DEFAULT_LIMIT);
        assertEquals(List.of("READY"), ended.lines);
    }
}
