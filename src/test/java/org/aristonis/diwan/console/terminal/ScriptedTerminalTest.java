// --- about start ---
// desc: Tests ScriptedTerminal: the order and end of the answers, what is recorded, that no
//   answer shows in any text, and use from two threads.
// outline: ScriptedTerminalTest
// --- about end ---
package org.aristonis.diwan.console.terminal;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import org.aristonis.diwan.console.internal.ListChecks;
import org.junit.jupiter.api.Test;

class ScriptedTerminalTest {

    private static final String MARKER = "MARK-7f3a";
    private static final int GUARD_SECONDS = 10;

    @Test
    void givesAnAnswerOnceAndThenTheEndForEver() {
        ScriptedTerminal terminal = Terminal.scripted("yes");

        Reply<String> first = terminal.readLine("q ");

        assertEquals("yes", first.value());
        assertEquals(List.of("q "), terminal.questions());
        assertTrue(terminal.readLine("again ").isEnd());
        assertTrue(terminal.readHidden("secret ").isEnd());
        assertTrue(terminal.readLine("last ").isEnd());
        assertEquals(List.of("q ", "again ", "secret ", "last "), terminal.questions());
    }

    @Test
    void plainAndHiddenReadsTakeFromOneQueue() {
        ScriptedTerminal terminal = Terminal.scripted("a", "b", "c");

        assertEquals("a", terminal.readLine("1 ").value());
        assertArrayEquals("b".toCharArray(), terminal.readHidden("2 ").value());
        assertEquals("c", terminal.readLine("3 ").value());
    }

    @Test
    void changingTheGivenArrayHasNoEffect() {
        String[] answers = {"first", "second"};
        ScriptedTerminal terminal = Terminal.scripted(answers);

        answers[0] = "changed";
        answers[1] = null;

        assertEquals("first", terminal.readLine("1 ").value());
        assertEquals("second", terminal.readLine("2 ").value());
    }

    @Test
    void nullAnswersAreRefused() {
        assertThrows(NullPointerException.class, () -> Terminal.scripted((String[]) null));
        assertThrows(NullPointerException.class, () -> Terminal.scripted("a", null));
    }

    @Test
    void aNullPromptIsRefusedAndTakesNoAnswer() {
        ScriptedTerminal terminal = Terminal.scripted("kept");

        assertThrows(NullPointerException.class, () -> terminal.readLine(null));
        assertThrows(NullPointerException.class, () -> terminal.readHidden(null));

        assertEquals("kept", terminal.readLine("q ").value());
        assertEquals(List.of("q "), terminal.questions());
    }

    @Test
    void holdsWhatWasWrittenToEachWriter() {
        ScriptedTerminal terminal = Terminal.scripted();

        terminal.output().print("result");
        terminal.errors().print("warning");

        assertEquals("result", terminal.outputText());
        assertEquals("warning", terminal.errorText());
    }

    @Test
    void isInteractiveAndTakesNoColour() {
        ScriptedTerminal terminal = Terminal.scripted();

        assertTrue(terminal.isInteractive());
        assertFalse(terminal.isColorOutput());
        assertFalse(terminal.isColorErrors());
    }

    @Test
    void theRecordedQuestionsRefuseEveryChange() {
        ScriptedTerminal terminal = Terminal.scripted("yes");
        terminal.readLine("q ");

        ListChecks.assertRefusesEveryChange(terminal.questions(), "other");
    }

    @Test
    void anAnswerIsInNoTextForm() {
        ScriptedTerminal terminal = Terminal.scripted(MARKER, MARKER);

        Reply<String> plain = terminal.readLine("q ");
        Reply<char[]> hidden = terminal.readHidden("p ");

        String texts = String.join("|", terminal.questions().toString(), terminal.outputText(),
                terminal.errorText(), terminal.toString(), plain.toString(), hidden.toString());
        assertFalse(texts.contains(MARKER), texts);
    }

    @Test
    void theOtherMethodsDoNotNeedTheMonitorOfTheTerminal() throws Exception {
        ScriptedTerminal terminal = Terminal.scripted("yes");
        ExecutorService other = Executors.newSingleThreadExecutor();
        try {
            synchronized (terminal) {
                Future<String> read = other.submit(() -> {
                    terminal.output().print("out");
                    terminal.errors().print("err");
                    boolean flags = terminal.isInteractive()
                            && !terminal.isColorOutput() && !terminal.isColorErrors();
                    String answer = terminal.readLine("q ").value();
                    return flags + answer + terminal.outputText() + terminal.errorText()
                            + terminal.questions();
                });

                assertEquals("trueyesouterr[q ]", read.get(GUARD_SECONDS, TimeUnit.SECONDS));
            }
        } finally {
            other.shutdownNow();
        }
    }

    @Test
    void twoThreadsGetEveryAnswerExactlyOnce() throws Exception {
        int count = 2000;
        String[] answers = new String[count];
        for (int i = 0; i < count; i++) {
            answers[i] = Integer.toString(i);
        }
        ScriptedTerminal terminal = Terminal.scripted(answers);
        CountDownLatch start = new CountDownLatch(1);
        ExecutorService readers = Executors.newFixedThreadPool(2);
        try {
            List<Future<List<String>>> reads = new ArrayList<>();
            for (int reader = 0; reader < 2; reader++) {
                reads.add(readers.submit(() -> {
                    start.await();
                    List<String> got = new ArrayList<>();
                    for (int i = 0; i < count / 2; i++) {
                        got.add(terminal.readLine("q ").value());
                    }
                    return got;
                }));
            }
            start.countDown();

            List<String> all = new ArrayList<>();
            for (Future<List<String>> read : reads) {
                all.addAll(read.get(GUARD_SECONDS, TimeUnit.SECONDS));
            }

            List<String> expected = new ArrayList<>(List.of(answers));
            Collections.sort(expected);
            Collections.sort(all);
            assertEquals(expected, all);
            assertEquals(count, terminal.questions().size());
        } finally {
            readers.shutdownNow();
        }
    }
}
