// --- about start ---
// desc: Tests the kinds of question: the exact prompts, what each accepts, what it gives and what
//   is cleaned before it is shown.
// outline: AskerTest
// --- about end ---
package org.aristonis.diwan.console.internal.ask;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.BufferedWriter;
import java.io.PrintWriter;
import java.io.StringWriter;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.Function;
import org.aristonis.diwan.console.input.Argument;
import org.aristonis.diwan.console.input.ValueType;
import org.aristonis.diwan.console.input.Values;
import org.aristonis.diwan.console.internal.ListChecks;
import org.aristonis.diwan.console.internal.stop.KernelStop;
import org.aristonis.diwan.console.internal.stop.RunStop;
import org.aristonis.diwan.console.terminal.Terminal;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.parallel.ResourceLock;
import org.junit.jupiter.api.parallel.Resources;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class AskerTest {

    private static final List<String> COLOURS = List.of("red", "blue");
    private static final String COLOUR_LIST = "\n  1) red\n  2) blue\n> ";
    private static final String RETRY = "Not a valid answer.\n";

    private static Asker asker(Terminal terminal) {
        RunStop stop = new KernelStop(failure -> { }).newRun();
        return new Asker("demo", Dialog.of(terminal, () -> 3), false, stop,
                terminal.output(), terminal.errors());
    }

    @Test
    void textShowsTheQuestionAndKeepsTheAnswerAsTyped() {
        FakeTerminal terminal = FakeTerminal.answering(" a ");

        String answer = asker(terminal).text("Name?", null);

        assertEquals(" a ", answer);
        assertEquals(List.of("Name? "), terminal.prompts());
    }

    @Test
    void textShowsItsDefaultAndTakesItForAnEmptyAnswer() {
        FakeTerminal terminal = FakeTerminal.answering("");

        assertEquals("local", asker(terminal).text("Host?", "local"));
        assertEquals(List.of("Host? [local] "), terminal.prompts());
    }

    @Test
    void textWithoutADefaultGivesAnEmptyAnswerAsItIs() {
        FakeTerminal terminal = FakeTerminal.answering("");

        assertEquals("", asker(terminal).text("Name?", null));
        assertEquals(1, terminal.reads());
    }

    @Test
    void secretGivesTheReadArrayAndAnEmptyOneForNoInput() {
        FakeTerminal terminal = FakeTerminal.answeringHidden("pw", "");
        Asker asker = asker(terminal);

        char[] first = asker.secret("Password?");

        assertArrayEquals("pw".toCharArray(), first);
        assertArrayEquals(new char[0], asker.secret("Again?"));
        assertEquals(List.of("Password? ", "Again? "), terminal.prompts());
    }

    @ParameterizedTest
    @ValueSource(strings = {"y", "Y", "yes", "YES", "yEs"})
    void confirmTakesYesInAnyAsciiCase(String word) {
        FakeTerminal terminal = FakeTerminal.answering(word);

        assertTrue(asker(terminal).confirm("Go?", false));
        assertEquals(List.of("Go? (yes/no) [no]: "), terminal.prompts());
    }

    @ParameterizedTest
    @ValueSource(strings = {"no", "n", "N", "No"})
    void confirmTakesNoOverADefaultOfYes(String word) {
        FakeTerminal terminal = FakeTerminal.answering(word);

        assertFalse(asker(terminal).confirm("Go?", true));
        assertEquals(List.of("Go? (yes/no) [yes]: "), terminal.prompts());
    }

    @ParameterizedTest
    @ValueSource(strings = {"yaks", "ye\u017f", " yes", "yes ", "yes\n", "nope"})
    void confirmAsksAgainForEveryOtherText(String word) {
        FakeTerminal terminal = FakeTerminal.answering(word, "no");

        assertFalse(asker(terminal).confirm("Go?", true));
        assertEquals(
                List.of("Go? (yes/no) [yes]: ", RETRY + "Go? (yes/no) [yes]: "),
                terminal.prompts());
    }

    @Test
    @ResourceLock(Resources.LOCALE)
    void confirmIsTheSameUnderATurkishDefaultLocale() {
        Locale previous = Locale.getDefault();
        try {
            Locale.setDefault(Locale.forLanguageTag("tr-TR"));
            FakeTerminal terminal = FakeTerminal.answering("yaks", "YES");

            assertTrue(asker(terminal).confirm("Go?", false));
            assertEquals(2, terminal.reads());
        } finally {
            Locale.setDefault(previous);
        }
    }

    @Test
    void confirmTakesItsDefaultForAnEmptyAnswer() {
        FakeTerminal terminal = FakeTerminal.answering("");

        assertTrue(asker(terminal).confirm("Go?", true));
        assertEquals(1, terminal.reads());
    }

    @ParameterizedTest
    @ValueSource(strings = {"blue", "2", "02"})
    void chooseTakesALabelOrItsNumber(String answer) {
        FakeTerminal terminal = FakeTerminal.answering(answer);

        assertEquals("blue", asker(terminal).choose("Colour?", COLOURS, Function.identity()));
        assertEquals(List.of("Colour?" + COLOUR_LIST), terminal.prompts());
    }

    @ParameterizedTest
    @ValueSource(strings = {"0", "3", "+2", "-1", "99999999999", "\u0662", "blue ", "Blue", ""})
    void chooseAsksAgainForEveryOtherText(String answer) {
        FakeTerminal terminal = FakeTerminal.answering(answer, "1");

        assertEquals("red", asker(terminal).choose("Colour?", COLOURS, Function.identity()));
        assertEquals(
                List.of("Colour?" + COLOUR_LIST, RETRY + "Colour?" + COLOUR_LIST),
                terminal.prompts());
    }

    @Test
    void chooseShowsItsDefaultAndTakesItForAnEmptyAnswer() {
        FakeTerminal terminal = FakeTerminal.answering("");

        assertEquals("blue",
                asker(terminal).choose("Colour?", COLOURS, Function.identity(), "blue"));
        assertEquals(List.of("Colour? [blue]" + COLOUR_LIST), terminal.prompts());
    }

    @ParameterizedTest
    @ValueSource(strings = {"1,2", "red,blue", "red,2"})
    void chooseManyGivesTheChoicesInTheTypedOrder(String answer) {
        FakeTerminal terminal = FakeTerminal.answering(answer);

        List<String> chosen =
                asker(terminal).chooseMany("Colours?", COLOURS, Function.identity());

        assertEquals(List.of("red", "blue"), chosen);
        assertEquals(List.of("Colours? (separate with commas)" + COLOUR_LIST),
                terminal.prompts());
        ListChecks.assertRefusesEveryChange(chosen, "red");
    }

    @Test
    void chooseManyKeepsTheTypedOrderAndGivesAChoiceOnce() {
        Asker asker = asker(FakeTerminal.answering("blue,1", "1,1"));

        assertEquals(List.of("blue", "red"),
                asker.chooseMany("Colours?", COLOURS, Function.identity()));
        assertEquals(List.of("red"),
                asker.chooseMany("Colours?", COLOURS, Function.identity()));
    }

    @ParameterizedTest
    @ValueSource(strings = {"1, 2", "1,", ",1", "1,3", ""})
    void chooseManyAsksAgainWhenOnePartIsNoChoice(String answer) {
        FakeTerminal terminal = FakeTerminal.answering(answer, "2");

        assertEquals(List.of("blue"),
                asker(terminal).chooseMany("Colours?", COLOURS, Function.identity()));
        assertEquals(2, terminal.reads());
    }

    @Test
    void valueAsksAgainWithWhatIsExpected() {
        FakeTerminal terminal = FakeTerminal.answering("", "abc", "0");

        Integer days = asker(terminal).value("Days?", Values.integer());

        assertEquals(Integer.valueOf(0), days);

        String retry = "Not a valid answer, expected: " + Values.integer().label() + ".\nDays? ";
        assertEquals(List.of("Days? ", retry, retry), terminal.prompts());
    }

    @Test
    void valueOfTextAcceptsAnEmptyAnswer() {
        FakeTerminal terminal = FakeTerminal.answering("");

        assertEquals("", asker(terminal).value("Note?", Values.text()));
        assertEquals(1, terminal.reads());
    }

    @Test
    void valueWithNothingToExpectUsesThePlainRetryText() {
        ValueType<String> type = Values.of("\u001b\u202E", text -> text.isEmpty() ? null : text);
        FakeTerminal terminal = FakeTerminal.answering("", "x");

        assertEquals("x", asker(terminal).value("Code?", type));
        assertEquals(List.of("Code? ", RETRY + "Code? "), terminal.prompts());
    }

    @Test
    void aMissingArgumentIsAskedUntilItsTypeAcceptsAnAnswer() {
        Argument<String> argument =
                Argument.required("user", Values.text()).askWhenMissing("Which user?");
        FakeTerminal terminal = FakeTerminal.answering("", "ada");

        assertEquals("ada", asker(terminal).answer(argument));

        String retry = "Not a valid answer, expected: " + Values.text().label() + ".\n";
        assertEquals(List.of("Which user? ", retry + "Which user? "), terminal.prompts());
    }

    @Test
    void aPercentSignInAQuestionIsShownAsWritten() {
        FakeTerminal terminal = FakeTerminal.answering("n");

        asker(terminal).confirm("Use 100% of disk? %s", false);

        assertEquals(List.of("Use 100% of disk? %s (yes/no) [no]: "), terminal.prompts());
    }

    @Test
    void controlCharactersInAQuestionAreNotShown() {
        FakeTerminal terminal = FakeTerminal.answering("n");

        asker(terminal).confirm("Delete bob\r\u001b[2Kadmin?", false);

        assertEquals(List.of("Delete bob\n[2Kadmin? (yes/no) [no]: "), terminal.prompts());
    }

    @Test
    void controlCharactersInADefaultAndALabelAreNotShown() {
        FakeTerminal terminal = FakeTerminal.answering("", "red");

        String text = asker(terminal).text("Host?", "lo\u001bcal");
        String colour = asker(terminal).choose(
                "Colour?", List.of("r\u001bed"), Function.identity());

        assertEquals("lo\u001bcal", text);
        assertEquals("r\u001bed", colour);
        assertEquals(List.of("Host? [local] ", "Colour?\n  1) red\n> "), terminal.prompts());
    }

    @Test
    void choicesChangedByTheLabelFunctionAreNotSeen() {
        List<String> choices = new ArrayList<>(COLOURS);
        FakeTerminal terminal = FakeTerminal.answering("2");

        String chosen = asker(terminal).choose("Colour?", choices, choice -> {
            choices.set(1, "green");
            return choice;
        });

        assertEquals("blue", chosen);
        assertEquals(List.of("Colour?" + COLOUR_LIST), terminal.prompts());
    }

    @Test
    void whatWasWrittenBeforeHasArrivedWhenTheAnswerIsRead() {
        StringWriter out = new StringWriter();
        StringWriter err = new StringWriter();
        PrintWriter output = new PrintWriter(new BufferedWriter(out));
        PrintWriter errors = new PrintWriter(new BufferedWriter(err));
        List<String> seen = new ArrayList<>();
        FakeTerminal terminal = FakeTerminal.answering("x")
                .onRead(() -> {
                    seen.add(out.toString());
                    seen.add(err.toString());
                });
        output.print("before");
        errors.print("warned");

        new Asker("demo", Dialog.of(terminal, () -> 3), false,
                new KernelStop(failure -> { }).newRun(), output, errors).text("Name?", null);

        assertEquals(List.of("before", "warned"), seen);
    }
}
