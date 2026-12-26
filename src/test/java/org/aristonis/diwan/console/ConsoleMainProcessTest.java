// --- about start ---
// desc: Tests the one line in main in a second JVM: the status of the process, the two streams,
//   their encoding and colour, a reader that is gone, an exit by a command and the hooks.
// outline: ConsoleMainProcessTest, child, linesOf, secondsSince
// --- about end ---
package org.aristonis.diwan.console;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.concurrent.TimeUnit;
import java.util.stream.Collectors;
import org.junit.jupiter.api.Test;

class ConsoleMainProcessTest {

    private static final long QUICK_SECONDS = 10;
    private static final String ESCAPE = "\u001b[";
    private static final List<String> UTF_8_STREAMS =
            List.of("-Dstdout.encoding=UTF-8", "-Dstderr.encoding=UTF-8");

    private static ChildJvm child(String scenario) throws IOException {
        return child(scenario, List.of(), Map.of());
    }

    private static ChildJvm child(String scenario, List<String> jvmArguments,
            Map<String, String> environment) throws IOException {
        return ChildJvm.start(MainChild.class, jvmArguments, List.of(scenario), environment);
    }

    private static List<String> linesOf(String text) {
        return text.lines().collect(Collectors.toList());
    }

    private static long secondsSince(long start) {
        return TimeUnit.NANOSECONDS.toSeconds(System.nanoTime() - start);
    }

    @Test
    void theProcessEndsWithTheStatusThatTheEndStepsGot() throws Exception {
        try (ChildJvm child = child("status")) {
            assertEquals(7, child.awaitExit(), child.errorText());
            assertEquals(List.of("end 7"), linesOf(child.output()));
        }
    }

    @Test
    void anErrorEndsTheProcessWithoutTheStopLimitAfterTheEndStepsGotStatusOne()
            throws Exception {
        long start = System.nanoTime();
        try (ChildJvm child = child("assertion")) {
            assertEquals(1, child.awaitExit(), child.errorText());
            assertTrue(secondsSince(start) < QUICK_SECONDS);
            assertEquals(List.of("end 1"), linesOf(child.output()));
            assertTrue(child.errorText().contains("AssertionError"), child.errorText());
        }
    }

    @Test
    void anErrorEndsTheProcessWhileAThreadOfTheApplicationStillRuns() throws Exception {
        long start = System.nanoTime();
        try (ChildJvm child = child("assertionWithLiveThread")) {
            assertEquals(1, child.awaitExit(), child.errorText());
            assertTrue(secondsSince(start) < QUICK_SECONDS);
            assertEquals(List.of("end 1"), linesOf(child.output()));
            assertTrue(child.errorText().contains("AssertionError"), child.errorText());
        }
    }

    @Test
    void aTerminalThatFailsEndsTheProcessToo() throws Exception {
        long start = System.nanoTime();
        try (ChildJvm child = child("failingTerminal")) {
            assertEquals(1, child.awaitExit(), child.errorText());
            assertTrue(secondsSince(start) < QUICK_SECONDS);
            assertEquals("", child.output());
            assertTrue(child.errorText().contains("UncheckedIOException"), child.errorText());
        }
    }

    @Test
    void theResultAndTheWarningEachReachOnlyTheirOwnStream() throws Exception {
        try (ChildJvm child = child("streams")) {
            assertEquals(0, child.awaitExit(), child.errorText());
            assertEquals(List.of("result"), linesOf(child.output()));
            assertEquals(List.of("warning"), linesOf(child.errorText()));
        }
    }

    @Test
    void forcedColourColoursTheTerminalOfTheProcess() throws Exception {
        try (ChildJvm child = child("streams", List.of(), Map.of("FORCE_COLOR", "1"))) {
            assertEquals(0, child.awaitExit(), child.errorText());
            assertTrue(child.errorText().contains(ESCAPE), child.errorText());
            assertFalse(child.output().contains(ESCAPE), child.output());
        }
    }

    @Test
    void forcedColourLeavesARunWithTwoWritersPlain() throws Exception {
        try (ChildJvm child = child("writers", List.of(), Map.of("FORCE_COLOR", "1"))) {
            assertEquals(0, child.awaitExit(), child.errorText());
            assertEquals("warning" + System.lineSeparator(), child.errorText());
        }
    }

    @Test
    void arabicTextArrivesUnchangedInTheConsoleEncoding() throws Exception {
        try (ChildJvm child = child("arabic", UTF_8_STREAMS, Map.of("LC_ALL", "C"))) {
            assertEquals(0, child.awaitExit(), child.errorText());
            assertArrayEquals(
                    (MainChild.ARABIC_RESULT + System.lineSeparator())
                            .getBytes(StandardCharsets.UTF_8),
                    child.outputBytes());
            assertEquals(List.of(MainChild.ARABIC_WARNING), linesOf(child.errorText()));
        }
    }

    @Test
    void aPrintedLineArrivesWhileTheCommandStillRuns() throws Exception {
        try (ChildJvm child = child("printedLine")) {
            child.awaitLine("line");
            child.write("\n");

            assertEquals(0, child.awaitExit(), child.errorText());
        }
    }

    @Test
    void aReaderThatIsGoneShowsInCheckErrorAndKeepsStatusAndErrorsClean() throws Exception {
        try (ChildJvm child = child("closedReader")) {
            child.awaitLine("first");
            child.closeOutput();
            child.write("\n");

            assertEquals(0, child.awaitExit(), child.errorText());
            assertEquals("", child.errorText());
        }
    }

    @Test
    void aCommandThatExitsEndsTheProcessWithItsStatusAndNoEndStep() throws Exception {
        long start = System.nanoTime();
        try (ChildJvm child = child("exit")) {
            assertEquals(3, child.awaitExit(), child.errorText());
            assertTrue(secondsSince(start) < QUICK_SECONDS);
            assertEquals("", child.output());
        }
    }

    @Test
    void aCommandThatAskedForTheStopAndExitsDoesNotWaitForTheLimit() throws Exception {
        long start = System.nanoTime();
        try (ChildJvm child = child("exitAfterCheck")) {
            assertEquals(3, child.awaitExit(), child.errorText());
            assertTrue(secondsSince(start) < QUICK_SECONDS);
        }
    }

    @Test
    void aRunFromCodeAddsNoHook() throws Exception {
        try (ChildJvm child = child("fromCode")) {
            assertEquals(0, child.awaitExit(), child.errorText());
            assertEquals(List.of("stopped false"), linesOf(child.output()));
        }
    }

    @Test
    void theEntryLeavesNoHookBehindWhenItsRunIsOver() throws Exception {
        try (ChildJvm child = child("afterRun")) {
            assertEquals(0, child.awaitExit(), child.errorText());
            assertEquals(List.of("status 0", "stopped false"), linesOf(child.output()));
        }
    }

    @Test
    void aRunThatStartsWhileTheProcessEndsRunsNothingButStillRefusesNull() throws Exception {
        try (ChildJvm child = child("ending")) {
            assertEquals(0, child.awaitExit(), child.errorText());
            assertEquals(List.of("status 1", "refused terminal", "refused word"),
                    linesOf(child.output()));
        }
    }
}
