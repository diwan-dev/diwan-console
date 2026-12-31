// --- about start ---
// desc: Tests Choices: which lists of choices and which defaults are refused before anything is
//   shown, and that a label comes before a number.
// outline: ChoicesTest
// --- about end ---
package org.aristonis.diwan.console.internal.ask;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.Arrays;
import java.util.List;
import java.util.function.Function;
import org.aristonis.diwan.console.exception.BadDefinitionReason;
import org.aristonis.diwan.console.exception.DiwanConsoleBadDefinitionException;
import org.aristonis.diwan.console.internal.stop.KernelStop;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.function.Executable;

class ChoicesTest {

    private final FakeTerminal terminal = FakeTerminal.answering("1", "1", "1");
    private final Asker asker = new Asker("demo", Dialog.of(terminal, () -> 3), false,
            new KernelStop(failure -> { }).newRun(), terminal.output(), terminal.errors());

    private void assertRefused(BadDefinitionReason reason, Executable question) {
        DiwanConsoleBadDefinitionException error =
                assertThrows(DiwanConsoleBadDefinitionException.class, question);
        assertEquals(reason, error.reason());
        assertEquals("demo", error.name());
        assertEquals(List.of(), terminal.prompts());
    }

    private void assertBadList(List<String> choices) {
        assertRefused(BadDefinitionReason.BAD_CHOICE_LIST,
                () -> asker.choose("Pick?", choices, Function.identity()));
        assertRefused(BadDefinitionReason.BAD_CHOICE_LIST,
                () -> asker.chooseMany("Pick?", choices, Function.identity()));
    }

    @Test
    void anEmptyListIsRefused() {
        assertBadList(List.of());
    }

    @Test
    void anEmptyBlankOrSplitLabelIsRefused() {
        assertBadList(List.of(""));
        assertBadList(List.of(" "));
        assertBadList(List.of("\u001b"));
        assertBadList(List.of("a\nb"));
        assertBadList(List.of("a\n"));
    }

    @Test
    void equalLabelsAreRefused() {
        assertBadList(List.of("a", "a"));
        assertBadList(List.of("a", "a\u001b"));
    }

    @Test
    void aCommaIsRefusedOnlyWhenSeveralCanBeChosen() {
        assertRefused(BadDefinitionReason.BAD_CHOICE_LIST,
                () -> asker.chooseMany("Pick?", List.of("a,b"), Function.identity()));

        assertEquals("a,b", asker.choose("Pick?", List.of("a,b"), Function.identity()));
    }

    @Test
    void aDefaultThatIsNotOfferedIsRefused() {
        assertRefused(BadDefinitionReason.DEFAULT_NOT_OFFERED,
                () -> asker.choose("Pick?", List.of("a"), Function.identity(), "b"));
    }

    @Test
    void nullPartsAreRefused() {
        List<String> choices = List.of("a");

        assertThrows(NullPointerException.class,
                () -> asker.choose(null, choices, Function.identity()));
        assertThrows(NullPointerException.class,
                () -> asker.choose("Pick?", null, Function.<String>identity()));
        assertThrows(NullPointerException.class,
                () -> asker.choose("Pick?", choices, null));
        assertThrows(NullPointerException.class,
                () -> asker.choose("Pick?", Arrays.asList("a", null), value -> "x" + value));
        assertThrows(NullPointerException.class,
                () -> asker.choose("Pick?", choices, value -> null));
        assertThrows(NullPointerException.class,
                () -> asker.choose("Pick?", choices, Function.identity(), null));
        assertEquals(List.of(), terminal.prompts());
    }

    @Test
    void aLabelComesBeforeANumber() {
        assertEquals("1", asker.choose("Pick?", List.of("2", "1"), Function.identity()));
    }
}
