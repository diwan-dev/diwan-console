// --- about start ---
// desc: Tests the asking loop: tries, defaults, nobody to answer, the end of the input, stops and
//   interruptions, faults of a terminal, hidden answers and two threads.
// outline: AskLoopTest
// --- about end ---
package org.aristonis.diwan.console.internal.ask;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;
import org.aristonis.diwan.console.exception.DiwanConsoleNoAnswerException;
import org.aristonis.diwan.console.exception.NoAnswerReason;
import org.aristonis.diwan.console.input.Argument;
import org.aristonis.diwan.console.input.ValueType;
import org.aristonis.diwan.console.input.Values;
import org.aristonis.diwan.console.internal.LeakChecks;
import org.aristonis.diwan.console.internal.stop.KernelStop;
import org.aristonis.diwan.console.internal.stop.RunStop;
import org.aristonis.diwan.console.terminal.Reply;
import org.aristonis.diwan.console.terminal.ScriptedTerminal;
import org.aristonis.diwan.console.terminal.Terminal;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.function.Executable;

class AskLoopTest {

    private static final String MARKER = "MARK-7f3a";
    private static final int GUARD_SECONDS = 10;
    private static final Argument<String> USER =
            Argument.required("user", Values.text()).askWhenMissing("Which user?");

    private final RunStop stop = new KernelStop(failure -> { }).newRun();

    private Asker asker(Terminal terminal) {
        return asker(Dialog.of(terminal, () -> 3), terminal, false, stop);
    }

    private static Asker asker(Dialog dialog, Terminal terminal, boolean quiet, RunStop stop) {
        return new Asker("demo", dialog, quiet, stop, terminal.output(), terminal.errors());
    }

    private static DiwanConsoleNoAnswerException noAnswer(
            NoAnswerReason reason, Executable question) {
        DiwanConsoleNoAnswerException error =
                assertThrows(DiwanConsoleNoAnswerException.class, question);
        assertEquals(reason, error.reason());
        assertEquals("demo", error.command());
        return error;
    }

    private static boolean isQuestionOpen(RunStop stop) {
        try {
            return stop.awaitEnd(0);
        } catch (InterruptedException interrupted) {
            throw new AssertionError(interrupted);
        }
    }

    @Test
    void threeWrongAnswersUseTheTriesAndAreNeverRepeated() {
        ScriptedTerminal terminal = Terminal.scripted(MARKER, MARKER, MARKER, "yes");

        DiwanConsoleNoAnswerException error = noAnswer(
                NoAnswerReason.TRIES_USED, () -> asker(terminal).confirm("Go?", false));

        assertEquals(3, terminal.questions().size());
        LeakChecks.assertHoldsNowhere(error, MARKER);
        assertFalse(terminal.questions().toString().contains(MARKER));
        assertFalse((terminal.outputText() + terminal.errorText()).contains(MARKER));
    }

    @Test
    void theSetNumberOfTriesIsUsed() {
        FakeTerminal terminal = FakeTerminal.answering("x", "x", "x");
        Asker asker = asker(Dialog.of(terminal, () -> 2), terminal, false, stop);

        noAnswer(NoAnswerReason.TRIES_USED, () -> asker.confirm("Go?", false));

        assertEquals(2, terminal.reads());
    }

    @Test
    void triesUsedOnAMissingArgumentIsAnError() {
        FakeTerminal terminal = FakeTerminal.answering("", "", "");

        noAnswer(NoAnswerReason.TRIES_USED, () -> asker(terminal).answer(USER));
        assertEquals(3, terminal.reads());
    }

    @Test
    void aRefusingValueTypeLeavesNoTypedText() {
        ValueType<String> type = Values.of("ticket", text -> {
            throw new IllegalStateException(text);
        });
        FakeTerminal terminal = FakeTerminal.answering(MARKER, MARKER, MARKER);

        DiwanConsoleNoAnswerException error = noAnswer(
                NoAnswerReason.TRIES_USED, () -> asker(terminal).value("Ticket?", type));

        LeakChecks.assertHoldsNowhere(error, MARKER);
        assertFalse(terminal.prompts().toString().contains(MARKER));
    }

    @Test
    void aLostCharacterIsAskedAgain() {
        FakeTerminal terminal = FakeTerminal.answering("a\uFFFD", "ab");

        assertEquals("ab", asker(terminal).text("Name?", "local"));
        assertEquals(
                List.of("Name? [local] ", "Not a valid answer.\nName? [local] "),
                terminal.prompts());
    }

    @Test
    void everyRefusedSecretIsFilledWithZeros() {
        FakeTerminal terminal = FakeTerminal.answeringHidden(
                MARKER + "\uFFFD", MARKER + "\uFFFD", MARKER + "\uFFFD");

        DiwanConsoleNoAnswerException error = noAnswer(
                NoAnswerReason.TRIES_USED, () -> asker(terminal).secret("Password?"));

        assertEquals(3, terminal.givenSecrets().size());
        for (char[] secret : terminal.givenSecrets()) {
            assertArrayEquals(new char[secret.length], secret);
        }
        LeakChecks.assertHoldsNowhere(error, MARKER);
        assertFalse(terminal.prompts().toString().contains(MARKER));
        assertFalse((terminal.outputText() + terminal.errorText()).contains(MARKER));
    }

    @Test
    void anAcceptedSecretIsKeptAndInNoText() {
        ScriptedTerminal terminal = Terminal.scripted(MARKER);

        char[] secret = asker(terminal).secret("Password?");

        assertArrayEquals(MARKER.toCharArray(), secret);
        assertFalse(terminal.questions().toString().contains(MARKER));
        assertFalse((terminal.outputText() + terminal.errorText()).contains(MARKER));
    }

    @Test
    void theEndOfTheInputStopsFurtherQuestionsOfTheDialogOnly() {
        ScriptedTerminal terminal = Terminal.scripted();
        Dialog dialog = Dialog.of(terminal, () -> 3);
        Asker asker = asker(dialog, terminal, false, stop);

        noAnswer(NoAnswerReason.END_OF_INPUT, () -> asker.text("First?", null));
        noAnswer(NoAnswerReason.END_OF_INPUT, () -> asker.text("Second?", null));

        assertEquals(List.of("First? "), terminal.questions());
        assertEquals("x", asker(terminal).text("Third?", "x"));
        assertEquals(List.of("First? ", "Third? [x] "), terminal.questions());
    }

    @Test
    void theEndOfTheInputGivesTheDefaultAndNothingForAMissingArgument() {
        ScriptedTerminal terminal = Terminal.scripted();
        Asker asker = asker(terminal);

        assertTrue(asker.confirm("Go?", true));
        assertNull(asker.answer(USER));

        assertEquals(List.of("Go? (yes/no) [yes]: "), terminal.questions());
    }

    @Test
    void theEndOfTheInputAtAMissingArgumentGivesNothing() {
        ScriptedTerminal terminal = Terminal.scripted();

        assertNull(asker(terminal).answer(USER));
        assertEquals(List.of("Which user? "), terminal.questions());
    }

    @Test
    void aTerminalThatIsNotInteractiveIsNeverRead() {
        FakeTerminal terminal = FakeTerminal.answering("yes").notInteractive();

        assertNobody(asker(terminal));
        assertEquals(0, terminal.reads());
    }

    @Test
    void aQuietRunNeverReads() {
        FakeTerminal terminal = FakeTerminal.answering("yes");

        assertNobody(asker(Dialog.of(terminal, () -> 3), terminal, true, stop));
        assertEquals(0, terminal.reads());
    }

    @Test
    void aSilencedDialogNeverReads() {
        FakeTerminal terminal = FakeTerminal.answering("yes");

        assertNobody(asker(Dialog.of(terminal, () -> 3).silenced(), terminal, false, stop));
        assertEquals(0, terminal.reads());
    }

    @Test
    void withoutATerminalNothingIsRead() {
        assertNobody(asker(Dialog.none(), Terminal.scripted(), false, stop));
    }

    private static void assertNobody(Asker asker) {
        assertTrue(asker.confirm("Go?", true));
        noAnswer(NoAnswerReason.NOBODY, () -> asker.text("Name?", null));
        noAnswer(NoAnswerReason.NOBODY, () -> asker.secret("Password?"));
        assertNull(asker.answer(USER));
    }

    @Test
    void aStopRequestedBeforeRefusesEvenTheDefault() {
        FakeTerminal terminal = FakeTerminal.answering("yes");
        stop.request();

        noAnswer(NoAnswerReason.INTERRUPTED, () -> asker(terminal).confirm("Go?", true));
        noAnswer(NoAnswerReason.INTERRUPTED, () -> asker(terminal).answer(USER));
        noAnswer(NoAnswerReason.INTERRUPTED,
                () -> asker(Dialog.none(), terminal, false, stop).confirm("Go?", true));

        assertEquals(0, terminal.reads());
    }

    @Test
    void aStopDuringTheReadDiscardsTheAnswer() {
        FakeTerminal terminal = FakeTerminal.answering("yes").onRead(stop::request);

        noAnswer(NoAnswerReason.INTERRUPTED, () -> asker(terminal).confirm("Go?", false));

        assertEquals(List.of("Go? (yes/no) [no]: "), terminal.prompts());
    }

    @Test
    void aStopDuringTheReadClearsTheSecret() {
        FakeTerminal terminal = FakeTerminal.answeringHidden(MARKER).onRead(stop::request);

        noAnswer(NoAnswerReason.INTERRUPTED, () -> asker(terminal).secret("Password?"));

        char[] secret = terminal.givenSecrets().get(0);
        assertArrayEquals(new char[MARKER.length()], secret);
        assertEquals(List.of("Password? "), terminal.prompts());
    }

    @Test
    void aStopTogetherWithTheEndRefusesTheDefault() {
        FakeTerminal terminal = new FakeTerminal().replying(Reply.end()).onRead(stop::request);

        noAnswer(NoAnswerReason.INTERRUPTED, () -> asker(terminal).confirm("Go?", true));

        assertEquals(List.of("Go? (yes/no) [yes]: "), terminal.prompts());
    }

    @Test
    void anInterruptedReadRequestsAStopAndRefusesTheDefault() {
        FakeTerminal terminal = new FakeTerminal().replying(Reply.interrupted());

        noAnswer(NoAnswerReason.INTERRUPTED, () -> asker(terminal).confirm("Delete?", true));

        assertTrue(stop.isRequested());
        assertEquals(List.of("Delete? (yes/no) [yes]: "), terminal.prompts());
    }

    @Test
    void anInterruptedReadOfAMissingArgumentIsAnError() {
        FakeTerminal terminal = new FakeTerminal().replying(Reply.interrupted());

        noAnswer(NoAnswerReason.INTERRUPTED, () -> asker(terminal).answer(USER));
        assertTrue(stop.isRequested());
    }

    @Test
    void theCleanupsOfAnInterruptionRunWithTheTerminalFree() {
        FakeTerminal terminal =
                new FakeTerminal().replying(Reply.interrupted()).replying(Reply.answer("ok"));
        AtomicReference<String> other = new AtomicReference<>();
        Asker second = asker(Dialog.of(terminal, () -> 3), terminal, false,
                new KernelStop(failure -> { }).newRun());
        stop.newScope().add(() -> {
            Thread thread = new Thread(() -> other.set(second.text("Other?", null)));
            thread.setDaemon(true);
            thread.start();
            join(thread);
        });

        noAnswer(NoAnswerReason.INTERRUPTED, () -> asker(terminal).confirm("Go?", true));

        assertEquals("ok", other.get());
    }

    @Test
    void aQuestionIsOpenOnlyWhileItIsRead() {
        AtomicReference<Boolean> inside = new AtomicReference<>();
        FakeTerminal terminal =
                FakeTerminal.answering("x").onRead(() -> inside.set(isQuestionOpen(stop)));

        asker(terminal).text("Name?", null);

        assertTrue(inside.get());
        assertFalse(isQuestionOpen(stop));
    }

    @Test
    void aThrowingReadPassesAndClosesTheQuestion() {
        IllegalStateException fault = new IllegalStateException("broken");
        FakeTerminal terminal = new FakeTerminal().onRead(() -> {
            throw fault;
        });

        IllegalStateException thrown = assertThrows(IllegalStateException.class,
                () -> asker(terminal).confirm("Go?", true));

        assertEquals(fault, thrown);
        assertFalse(isQuestionOpen(stop));
        assertEquals(1, terminal.reads());
    }

    @Test
    void aReadThatReturnsNothingIsAFault() {
        FakeTerminal terminal = new FakeTerminal() {
            @Override
            public Reply<String> readLine(String prompt) {
                return null;
            }

            @Override
            public Reply<char[]> readHidden(String prompt) {
                return null;
            }
        };

        NullPointerException plain = assertThrows(NullPointerException.class,
                () -> asker(terminal).confirm("Go?", true));
        NullPointerException hidden = assertThrows(NullPointerException.class,
                () -> asker(terminal).secret("Password?"));

        assertEquals("Terminal.readLine returned null", plain.getMessage());
        assertEquals("Terminal.readHidden returned null", hidden.getMessage());
        assertFalse(isQuestionOpen(stop));
    }

    @Test
    void theTriesOfOneQuestionStayTogetherAcrossThreads() throws InterruptedException {
        CountDownLatch firstRead = new CountDownLatch(1);
        CountDownLatch release = new CountDownLatch(1);
        FakeTerminal terminal = FakeTerminal.answering("x", "yes", "no").onRead(() -> {
            firstRead.countDown();
            await(release);
        });
        AtomicReference<Boolean> first = new AtomicReference<>();
        AtomicReference<Boolean> second = new AtomicReference<>();
        Thread one = new Thread(() -> first.set(asker(terminal).confirm("One?", false)));
        Thread two = new Thread(() -> second.set(asker(terminal).confirm("Two?", true)));
        one.setDaemon(true);
        two.setDaemon(true);

        one.start();
        await(firstRead);
        two.start();
        long start = System.nanoTime();
        while (two.getState() != Thread.State.BLOCKED) {
            assertTrue(System.nanoTime() - start < TimeUnit.SECONDS.toNanos(GUARD_SECONDS));
            Thread.onSpinWait();
        }
        assertEquals(List.of("One? (yes/no) [no]: "), terminal.prompts());
        release.countDown();
        join(one);
        join(two);

        assertEquals(List.of(
                "One? (yes/no) [no]: ",
                "Not a valid answer.\nOne? (yes/no) [no]: ",
                "Two? (yes/no) [yes]: "), terminal.prompts());
        assertTrue(first.get());
        assertFalse(second.get());
    }

    private static void await(CountDownLatch latch) {
        try {
            assertTrue(latch.await(GUARD_SECONDS, TimeUnit.SECONDS));
        } catch (InterruptedException interrupted) {
            throw new AssertionError(interrupted);
        }
    }

    private static void join(Thread thread) {
        try {
            thread.join(TimeUnit.SECONDS.toMillis(GUARD_SECONDS));
        } catch (InterruptedException interrupted) {
            throw new AssertionError(interrupted);
        }
        assertFalse(thread.isAlive());
    }
}
