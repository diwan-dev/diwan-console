// --- about start ---
// desc: Tests what a run frame carries and what each of its copies changes.
// outline: RunFrameTest, plain, atTerminal, confirm
// --- about end ---
package org.aristonis.diwan.console.internal.run;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.PrintWriter;
import java.io.StringWriter;
import org.aristonis.diwan.console.Verbosity;
import org.aristonis.diwan.console.exception.DiwanConsoleNoAnswerException;
import org.aristonis.diwan.console.exception.NoAnswerReason;
import org.aristonis.diwan.console.internal.ask.Asker;
import org.aristonis.diwan.console.internal.stop.RunStop;
import org.aristonis.diwan.console.terminal.ScriptedTerminal;
import org.aristonis.diwan.console.terminal.Terminal;
import org.junit.jupiter.api.Test;

class RunFrameTest {

    private final PrintWriter output = new PrintWriter(new StringWriter());
    private final PrintWriter errors = new PrintWriter(new StringWriter());
    private final RunStop stop = TestRuns.stop();

    @Test
    void aPlainFrameKeepsItsPartsHasNoColourAndNeverAsks() {
        RunFrame frame = plain();

        assertSame(output, frame.output());
        assertSame(errors, frame.errors());
        assertSame(stop, frame.stop());
        assertEquals(Verbosity.VERBOSE, frame.level());
        assertFalse(frame.isColorOutput());
        assertFalse(frame.isColorErrors());
        assertEquals(NoAnswerReason.NOBODY, refusal(frame));
    }

    @Test
    void aFrameAtATerminalKeepsEachColourAndAsksThere() {
        ScriptedTerminal terminal = Terminal.scripted("no");

        RunFrame frame = atTerminal(terminal, true, false);

        assertTrue(frame.isColorOutput());
        assertFalse(frame.isColorErrors());
        assertEquals(Verbosity.NORMAL, frame.level());
        assertFalse(confirm(frame));
        assertEquals(1, terminal.questions().size());
    }

    @Test
    void atChangesOnlyTheLevel() {
        ScriptedTerminal terminal = Terminal.scripted();
        RunFrame frame = atTerminal(terminal, true, true);

        RunFrame quieter = frame.at(Verbosity.DEBUG);

        assertEquals(Verbosity.DEBUG, quieter.level());
        assertEquals(Verbosity.NORMAL, frame.level());
        assertSame(output, quieter.output());
        assertSame(errors, quieter.errors());
        assertSame(stop, quieter.stop());
        assertTrue(quieter.isColorOutput());
        assertTrue(quieter.isColorErrors());
    }

    @Test
    void theEndOfTheInputIsSharedWithACopyAtAnotherLevel() {
        ScriptedTerminal terminal = Terminal.scripted();
        RunFrame frame = atTerminal(terminal, false, false);
        assertEquals(NoAnswerReason.END_OF_INPUT, refusal(frame));

        NoAnswerReason reason = refusal(frame.at(Verbosity.DEBUG));

        assertEquals(NoAnswerReason.END_OF_INPUT, reason);
        assertEquals(1, terminal.questions().size());
    }

    @Test
    void withoutAskingKeepsTheWritersAndColourAndNeverAsks() {
        ScriptedTerminal terminal = Terminal.scripted("yes");

        RunFrame frame = atTerminal(terminal, true, true).withoutAsking();

        assertSame(output, frame.output());
        assertSame(errors, frame.errors());
        assertTrue(frame.isColorOutput());
        assertEquals(NoAnswerReason.NOBODY, refusal(frame));
        assertTrue(terminal.questions().isEmpty());
    }

    @Test
    void silencedGivesTwoNewDiscardingWritersNoColourNoQuestionAndTheSameStop() {
        ScriptedTerminal terminal = Terminal.scripted("yes");
        RunFrame frame = atTerminal(terminal, true, true).at(Verbosity.DEBUG);

        RunFrame silent = frame.silenced();

        assertNotSame(output, silent.output());
        assertNotSame(errors, silent.errors());
        assertNotSame(silent.output(), silent.errors());
        assertNotSame(silent.output(), frame.silenced().output());
        silent.output().println("dropped");
        silent.errors().println("dropped");
        assertFalse(silent.output().checkError());
        assertFalse(silent.errors().checkError());
        assertFalse(silent.isColorOutput());
        assertFalse(silent.isColorErrors());
        assertSame(stop, silent.stop());
        assertEquals(Verbosity.DEBUG, silent.level());
        assertEquals(NoAnswerReason.NOBODY, refusal(silent));
        assertTrue(terminal.questions().isEmpty());
    }

    @Test
    void aNullPartIsRefused() {
        Class<NullPointerException> refused = NullPointerException.class;
        Verbosity level = Verbosity.NORMAL;
        Terminal terminal = Terminal.scripted();

        assertThrows(refused, () -> RunFrame.plain(null, errors, level, stop));
        assertThrows(refused, () -> RunFrame.plain(output, null, level, stop));
        assertThrows(refused, () -> RunFrame.plain(output, errors, null, stop));
        assertThrows(refused, () -> RunFrame.plain(output, errors, level, null));
        assertThrows(refused,
                () -> RunFrame.atTerminal(null, output, errors, false, false, () -> 3, stop));
        assertThrows(refused,
                () -> RunFrame.atTerminal(terminal, null, errors, false, false, () -> 3, stop));
        assertThrows(refused,
                () -> RunFrame.atTerminal(terminal, output, null, false, false, () -> 3, stop));
        assertThrows(refused,
                () -> RunFrame.atTerminal(terminal, output, errors, false, false, null, stop));
        assertThrows(refused,
                () -> RunFrame.atTerminal(terminal, output, errors, false, false, () -> 3, null));
        assertThrows(refused, () -> plain().at(null));
    }

    private RunFrame plain() {
        return RunFrame.plain(output, errors, Verbosity.VERBOSE, stop);
    }

    private RunFrame atTerminal(Terminal terminal, boolean colorOutput, boolean colorErrors) {
        return RunFrame.atTerminal(
                terminal, output, errors, colorOutput, colorErrors, () -> 3, stop);
    }

    // A yes or no question without a default does not exist, so a text question shows the reason.
    private static NoAnswerReason refusal(RunFrame frame) {
        Asker asker = asker(frame);
        return assertThrows(DiwanConsoleNoAnswerException.class, () -> asker.text("Name?", null))
                .reason();
    }

    private static boolean confirm(RunFrame frame) {
        return asker(frame).confirm("Go?", true);
    }

    private static Asker asker(RunFrame frame) {
        return new Asker(
                "deploy", frame.dialog(), false, frame.stop(), frame.output(), frame.errors());
    }
}
