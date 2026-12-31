// --- about start ---
// desc: Tests that each kind of question of a prompt reaches the asker and refuses a null.
// outline: PromptTest, promptAt
// --- about end ---
package org.aristonis.diwan.console;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.PrintWriter;
import java.io.StringWriter;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.function.Function;
import org.aristonis.diwan.console.exception.DiwanConsoleNoAnswerException;
import org.aristonis.diwan.console.exception.NoAnswerReason;
import org.aristonis.diwan.console.input.ValueType;
import org.aristonis.diwan.console.input.Values;
import org.aristonis.diwan.console.internal.ask.Asker;
import org.aristonis.diwan.console.internal.ask.Dialog;
import org.aristonis.diwan.console.internal.run.TestRuns;
import org.aristonis.diwan.console.terminal.ScriptedTerminal;
import org.aristonis.diwan.console.terminal.Terminal;
import org.junit.jupiter.api.Test;

class PromptTest {

    private static final List<String> COLOURS = Arrays.asList("red", "blue");
    private static final String MENU = "\n  1) red\n  2) blue\n> ";

    @Test
    void textGivesTheAnswerAndTheDefaultOnAnEmptyOne() {
        ScriptedTerminal terminal = Terminal.scripted("ann", "");
        Prompt prompt = promptAt(terminal);

        assertEquals("ann", prompt.text("Name?"));
        assertEquals("bob", prompt.text("Name?", "bob"));
        assertEquals(Arrays.asList("Name? ", "Name? [bob] "), terminal.questions());
    }

    @Test
    void secretGivesTheTypedCharacters() {
        ScriptedTerminal terminal = Terminal.scripted("key");

        char[] secret = promptAt(terminal).secret("Key?");

        assertArrayEquals("key".toCharArray(), secret);
        assertEquals(Collections.singletonList("Key? "), terminal.questions());
    }

    @Test
    void confirmGivesTheAnswerAndTheDefaultOnAnEmptyOne() {
        ScriptedTerminal terminal = Terminal.scripted("no", "");
        Prompt prompt = promptAt(terminal);

        assertFalse(prompt.confirm("Go?", true));
        assertTrue(prompt.confirm("Go?", true));
        assertEquals("Go? (yes/no) [yes]: ", terminal.questions().get(0));
    }

    @Test
    void chooseGivesTheChoiceAndTheDefaultOnAnEmptyOne() {
        ScriptedTerminal terminal = Terminal.scripted("2", "");
        Prompt prompt = promptAt(terminal);

        assertEquals("blue", prompt.choose("Colour?", COLOURS, Function.identity()));
        assertEquals("blue", prompt.choose("Colour?", COLOURS, Function.identity(), "blue"));
        assertEquals(Arrays.asList("Colour?" + MENU, "Colour? [blue]" + MENU),
                terminal.questions());
    }

    @Test
    void chooseManyGivesTheChoicesInTheTypedOrder() {
        ScriptedTerminal terminal = Terminal.scripted("blue,1");

        List<String> chosen =
                promptAt(terminal).chooseMany("Colour?", COLOURS, Function.identity());

        assertEquals(Arrays.asList("blue", "red"), chosen);
        assertEquals(Collections.singletonList("Colour? (separate with commas)" + MENU),
                terminal.questions());
    }

    @Test
    void valueGivesWhatTheTypeReads() {
        ScriptedTerminal terminal = Terminal.scripted("7");

        int days = promptAt(terminal).value("Days?", Values.integer());

        assertEquals(7, days);
        assertEquals(Collections.singletonList("Days? "), terminal.questions());
    }

    @Test
    void withNobodyToAnswerThereIsNoAnswer() {
        Prompt prompt = prompt(Dialog.none());

        DiwanConsoleNoAnswerException error = assertThrows(
                DiwanConsoleNoAnswerException.class, () -> prompt.text("Name?"));

        assertEquals(NoAnswerReason.NOBODY, error.reason());
        assertEquals("deploy", error.command());
    }

    @Test
    void aNullIsRefusedByTheNameOfTheParameterBeforeAnythingIsShown() {
        ScriptedTerminal terminal = Terminal.scripted("x");
        Prompt prompt = promptAt(terminal);
        Function<String, String> label = Function.identity();
        ValueType<Integer> type = Values.integer();

        assertRefused("question", () -> prompt.text(null));
        assertRefused("question", () -> prompt.text(null, "a"));
        assertRefused("defaultValue", () -> prompt.text("q", null));
        assertRefused("question", () -> prompt.secret(null));
        assertRefused("question", () -> prompt.confirm(null, true));
        assertRefused("question", () -> prompt.choose(null, COLOURS, label));
        assertRefused("choices", () -> prompt.choose("q", null, label));
        assertRefused("label", () -> prompt.choose("q", COLOURS, null));
        assertRefused("question", () -> prompt.choose(null, COLOURS, label, "red"));
        assertRefused("choices", () -> prompt.choose("q", null, label, "red"));
        assertRefused("label", () -> prompt.choose("q", COLOURS, null, "red"));
        assertRefused("defaultValue", () -> prompt.choose("q", COLOURS, label, null));
        assertRefused("question", () -> prompt.chooseMany(null, COLOURS, label));
        assertRefused("choices", () -> prompt.chooseMany("q", null, label));
        assertRefused("label", () -> prompt.chooseMany("q", COLOURS, null));
        assertRefused("question", () -> prompt.value(null, type));
        assertRefused("type", () -> prompt.value("q", null));
        assertTrue(terminal.questions().isEmpty());
    }

    private static void assertRefused(String name, Runnable call) {
        NullPointerException error = assertThrows(NullPointerException.class, call::run);
        assertEquals(name, error.getMessage());
    }

    private static Prompt promptAt(ScriptedTerminal terminal) {
        return prompt(Dialog.of(terminal, () -> 3));
    }

    private static Prompt prompt(Dialog dialog) {
        PrintWriter writer = new PrintWriter(new StringWriter());
        return new Prompt(
                new Asker("deploy", dialog, false, TestRuns.stop(), writer, writer));
    }
}
