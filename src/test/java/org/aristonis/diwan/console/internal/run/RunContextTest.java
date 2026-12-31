// --- about start ---
// desc: Tests what a run context gives to its run and to a called command, and how long its
//   cleanups stay.
// outline: RunContextTest, contextAt, frameAt
// --- about end ---
package org.aristonis.diwan.console.internal.run;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.BufferedWriter;
import java.io.PrintWriter;
import java.io.StringWriter;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import org.aristonis.diwan.console.Verbosity;
import org.aristonis.diwan.console.internal.stop.RunStop;
import org.aristonis.diwan.console.terminal.ScriptedTerminal;
import org.aristonis.diwan.console.terminal.Terminal;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

class RunContextTest {

    private final PrintWriter output = new PrintWriter(new StringWriter());
    private final PrintWriter errors = new PrintWriter(new StringWriter());
    private final List<Object> received = new ArrayList<>();
    private final RunStop stop = TestRuns.stop();
    private final RunContext.Caller caller = (command, arguments, frame) -> {
        received.addAll(Arrays.asList(command, arguments, frame));
        return 7;
    };

    @ParameterizedTest
    @EnumSource(mode = EnumSource.Mode.EXCLUDE, names = "QUIET")
    void aRunThatIsNotQuietWritesToTheWritersOfTheCaller(Verbosity level) {
        RunContext context = contextAt(level);

        assertSame(output, context.output());
        assertSame(errors, context.errors());
        assertEquals(level, context.level());
    }

    @Test
    void eachQuietContextHasItsOwnDiscardingOutput() {
        RunContext first = contextAt(Verbosity.QUIET);
        RunContext second = contextAt(Verbosity.QUIET);

        assertNotSame(output, first.output());
        assertSame(first.output(), first.output());
        assertNotSame(first.output(), second.output());
        assertSame(errors, first.errors());
    }

    @Test
    void aQuietCallHandsOnTheTrueWritersAndTheQuietLevel() {
        List<String> words = Arrays.asList("a", "b");

        int status = contextAt(Verbosity.QUIET).call("cache:clear", words, false);

        assertEquals(7, status);
        assertEquals("cache:clear", received.get(0));
        assertSame(words, received.get(1));
        RunFrame handed = (RunFrame) received.get(2);
        assertSame(output, handed.output());
        assertSame(errors, handed.errors());
        assertSame(stop, handed.stop());
        assertEquals(Verbosity.QUIET, handed.level());
    }

    @Test
    void aSilentCallHandsOnASilencedFrameAtTheSameLevel() {
        RunFrame frame = RunFrame.atTerminal(
                Terminal.scripted(), output, errors, true, true, () -> 3, stop)
                .at(Verbosity.DEBUG);

        int status = new RunContext(frame, caller)
                .call("cache:clear", Arrays.asList("a"), true);

        assertEquals(7, status);
        RunFrame handed = (RunFrame) received.get(2);
        assertNotSame(output, handed.output());
        assertNotSame(errors, handed.errors());
        assertFalse(handed.isColorOutput());
        assertFalse(handed.isColorErrors());
        assertSame(stop, handed.stop());
        assertEquals(Verbosity.DEBUG, handed.level());
    }

    @Test
    void theColourAndTheStopAreThoseOfTheFrame() {
        RunContext context = new RunContext(
                RunFrame.atTerminal(
                        Terminal.scripted(), output, errors, true, false, () -> 3, stop),
                caller);

        assertTrue(context.isColorOutput());
        assertFalse(context.isColorErrors());
        assertSame(stop, context.stop());
    }

    @Test
    void aCleanupRunsWhenTheStopIsRequested() {
        AtomicInteger runs = new AtomicInteger();
        contextAt(Verbosity.NORMAL).onStop(runs::incrementAndGet);

        stop.request();

        assertEquals(1, runs.get());
    }

    @Test
    void theCleanupOfAClosedContextDoesNotRunAndTheOtherLevelStays() {
        AtomicInteger closedRuns = new AtomicInteger();
        AtomicInteger openRuns = new AtomicInteger();
        RunContext outer = contextAt(Verbosity.NORMAL);
        RunContext inner = contextAt(Verbosity.NORMAL);
        outer.onStop(openRuns::incrementAndGet);
        inner.onStop(closedRuns::incrementAndGet);

        inner.close();
        inner.onStop(closedRuns::incrementAndGet);
        stop.request();

        assertEquals(0, closedRuns.get());
        assertEquals(1, openRuns.get());
    }

    @Test
    void anOuterCleanupRemovedInANestedCallDoesNotRun() {
        AtomicInteger outerRuns = new AtomicInteger();
        AtomicInteger innerRuns = new AtomicInteger();
        RunContext outer = contextAt(Verbosity.NORMAL);
        Runnable takeBack = outer.onStop(outerRuns::incrementAndGet);
        RunContext inner = contextAt(Verbosity.NORMAL);
        inner.onStop(innerRuns::incrementAndGet);

        takeBack.run();
        stop.request();

        assertEquals(0, outerRuns.get());
        assertEquals(1, innerRuns.get());
    }

    @Test
    void theAskerFlushesBothTrueWritersBeforeItsQuestion() {
        StringWriter written = new StringWriter();
        StringWriter warned = new StringWriter();
        PrintWriter buffered = new PrintWriter(new BufferedWriter(written));
        PrintWriter bufferedErrors = new PrintWriter(new BufferedWriter(warned));
        ScriptedTerminal terminal = Terminal.scripted("yes");
        RunContext context = new RunContext(
                RunFrame.atTerminal(
                        terminal, buffered, bufferedErrors, false, false, () -> 3, stop),
                caller);
        buffered.print("before");
        bufferedErrors.print("careful");

        boolean answer = context.asker("deploy").confirm("Go?", false);

        assertTrue(answer);
        assertEquals("before", written.toString());
        assertEquals("careful", warned.toString());
    }

    @Test
    void theAskerOfAQuietRunAsksNobody() {
        ScriptedTerminal terminal = Terminal.scripted("yes");
        RunContext context = new RunContext(
                RunFrame.atTerminal(terminal, output, errors, false, false, () -> 3, stop)
                        .at(Verbosity.QUIET),
                caller);

        boolean answer = context.asker("deploy").confirm("Go?", false);

        assertFalse(answer);
        assertTrue(terminal.questions().isEmpty());
    }

    @Test
    void aNullPartIsRefused() {
        Class<NullPointerException> refused = NullPointerException.class;
        RunFrame frame = frameAt(Verbosity.NORMAL);

        assertThrows(refused, () -> new RunContext(null, caller));
        assertThrows(refused, () -> new RunContext(frame, null));
        assertThrows(refused, () -> new RunContext(frame, caller).onStop(null));
        assertThrows(refused, () -> new RunContext(frame, caller).asker(null));
    }

    private RunContext contextAt(Verbosity level) {
        return new RunContext(frameAt(level), caller);
    }

    private RunFrame frameAt(Verbosity level) {
        return RunFrame.plain(output, errors, level, stop);
    }
}
