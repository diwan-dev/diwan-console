// --- about start ---
// desc: Tests Argument: the readers of each factory, copies and identity, the question of a
//   missing argument, bad definitions and toString.
// outline: ArgumentTest
// --- about end ---
package org.aristonis.diwan.console.input;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.aristonis.diwan.console.exception.BadDefinitionReason;
import org.aristonis.diwan.console.exception.DiwanConsoleBadDefinitionException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.function.Executable;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class ArgumentTest {

    private final ValueType<String> text = Values.text();

    @Test
    void requiredArgumentHasNoDefaultAndIsNotAList() {
        Argument<String> argument = Argument.required("path", text);

        assertEquals("path", argument.name());
        assertEquals("", argument.description());
        assertSame(text, argument.type());
        assertTrue(argument.isRequired());
        assertFalse(argument.isList());
        assertEquals(Optional.empty(), argument.defaultValue());
    }

    @Test
    void valueArgumentKeepsItsDefault() {
        ValueType<Integer> type = Values.integer();

        Argument<Integer> argument = Argument.value("days", type, 30);

        assertEquals("days", argument.name());
        assertSame(type, argument.type());
        assertFalse(argument.isRequired());
        assertFalse(argument.isList());
        assertEquals(Optional.of(30), argument.defaultValue());
    }

    @Test
    void optionalArgumentHasTheTypeOfOneElement() {
        Argument<Optional<String>> argument = Argument.optional("target", text);

        assertEquals("target", argument.name());
        assertSame(text, argument.type());
        assertFalse(argument.isRequired());
        assertFalse(argument.isList());
        assertEquals(Optional.empty(), argument.defaultValue());
    }

    @Test
    void listArgumentHasTheTypeOfOneElement() {
        Argument<List<String>> argument = Argument.list("files", text);

        assertEquals("files", argument.name());
        assertSame(text, argument.type());
        assertFalse(argument.isRequired());
        assertTrue(argument.isList());
        assertEquals(Optional.empty(), argument.defaultValue());
    }

    @Test
    void descriptionReturnsACopyAndLeavesTheOriginal() {
        Argument<Integer> original = Argument.value("days", Values.integer(), 30);

        Argument<Integer> copy = original.description("How many days");

        assertNotSame(original, copy);
        assertEquals("How many days", copy.description());
        assertEquals("", original.description());
        assertEquals("days", copy.name());
        assertSame(original.type(), copy.type());
        assertEquals(Optional.of(30), copy.defaultValue());
        assertFalse(copy.isRequired());
        assertFalse(copy.isList());
    }

    @Test
    void everyCopyOfOneArgumentIsTheSameMapKey() {
        Argument<String> original = Argument.required("path", text);
        Argument<String> first = original.description("d");
        Argument<String> second = first.description("e");
        Map<Input<?>, String> values = new HashMap<>();
        values.put(original, "kept");

        assertEquals(original, first);
        assertEquals(first, original);
        assertEquals(original, second);
        assertEquals(original.hashCode(), second.hashCode());
        assertEquals("kept", values.get(second));
    }

    @Test
    void twoArgumentsWithOneNameAreNotEqual() {
        Argument<String> first = Argument.required("path", text);
        Argument<String> second = Argument.required("path", text);

        assertNotEquals(first, second);
        assertNotEquals(second.description("d"), first);
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "Days", "1days", "-days", "days-", "a--b", "a_b", "days\n",
            "days\r"})
    void refusesABadName(String bad) {
        String name = new String(bad);

        assertDefinitionError(bad, BadDefinitionReason.BAD_NAME,
                () -> Argument.required(name, text));
        assertDefinitionError(bad, BadDefinitionReason.BAD_NAME,
                () -> Argument.value(name, text, "x"));
        assertDefinitionError(bad, BadDefinitionReason.BAD_NAME,
                () -> Argument.optional(name, text));
        assertDefinitionError(bad, BadDefinitionReason.BAD_NAME,
                () -> Argument.list(name, text));
    }

    @Test
    void refusesANullDefault() {
        assertDefinitionError("days", BadDefinitionReason.NULL_DEFAULT,
                () -> Argument.value("days", Values.integer(), null));
    }

    @Test
    void reportsABadNameBeforeANullDefault() {
        assertDefinitionError("Days", BadDefinitionReason.BAD_NAME,
                () -> Argument.value("Days", text, null));
    }

    @Test
    void acceptsANameThatIsReservedForOptions() {
        Argument<String> argument = Argument.required(new String("help"), text);

        assertEquals("help", argument.name());
    }

    @Test
    void refusesNullNameTypeAndDescription() {
        Argument<String> argument = Argument.required("path", text);

        assertThrows(NullPointerException.class, () -> Argument.required(null, text));
        assertThrows(NullPointerException.class, () -> Argument.required("path", null));
        assertThrows(NullPointerException.class, () -> Argument.value(null, text, "x"));
        assertThrows(NullPointerException.class, () -> Argument.value("path", null, null));
        assertThrows(NullPointerException.class, () -> Argument.optional("path", null));
        assertThrows(NullPointerException.class, () -> Argument.list(null, text));
        assertThrows(NullPointerException.class, () -> argument.description(null));
    }

    @Test
    void toStringHoldsOnlyTheKindAndTheName() {
        Argument<String> argument =
                Argument.value("days", text, "zqxsecret").description("zqxsecret");

        assertEquals("argument days", argument.toString());
    }

    @Test
    void anArgumentHasNoQuestionUnlessItIsGivenOne() {
        assertEquals(Optional.empty(), Argument.required("path", text).missingQuestion());
        assertEquals(Optional.empty(), Argument.value("path", text, "x").missingQuestion());
    }

    @Test
    void askWhenMissingGivesACopyAndLeavesTheOriginalAsItWas() {
        Argument<String> original = Argument.required("path", text).description("d");

        Argument<String> asking = original.askWhenMissing("Which path?");

        assertNotSame(original, asking);
        assertEquals(Optional.of("Which path?"), asking.missingQuestion());
        assertEquals(Optional.empty(), original.missingQuestion());
        assertEquals("d", asking.description());
        assertTrue(asking.isRequired());
        assertEquals(original, asking);
        assertEquals(original.hashCode(), asking.hashCode());
    }

    @Test
    void aDescriptionAddedLaterKeepsTheQuestion() {
        Argument<String> argument = Argument.required("path", text)
                .askWhenMissing("Which path?")
                .description("d");

        assertEquals(Optional.of("Which path?"), argument.missingQuestion());
        assertEquals("d", argument.description());
    }

    @Test
    void aSecondQuestionReplacesTheFirst() {
        Argument<String> argument = Argument.required("path", text)
                .askWhenMissing("Which path?")
                .askWhenMissing("Which folder?");

        assertEquals(Optional.of("Which folder?"), argument.missingQuestion());
    }

    @Test
    void refusesAQuestionOnAnArgumentThatIsNotRequired() {
        assertDefinitionError("days", BadDefinitionReason.QUESTION_NOT_ALLOWED,
                () -> Argument.value("days", text, "x").askWhenMissing("How many?"));
        assertDefinitionError("note", BadDefinitionReason.QUESTION_NOT_ALLOWED,
                () -> Argument.optional("note", text).askWhenMissing("Which note?"));
        assertDefinitionError("files", BadDefinitionReason.QUESTION_NOT_ALLOWED,
                () -> Argument.list("files", text).askWhenMissing("Which files?"));
    }

    @Test
    void refusesANullQuestion() {
        Argument<String> argument = Argument.required("path", text);

        assertThrows(NullPointerException.class, () -> argument.askWhenMissing(null));
    }

    @ParameterizedTest
    @ValueSource(strings = {"", " ", " \t\n ", "\u2003"})
    void refusesABlankQuestion(String blank) {
        Argument<String> argument = Argument.required("path", text);

        assertThrows(IllegalArgumentException.class, () -> argument.askWhenMissing(blank));
    }

    private static void assertDefinitionError(String name, BadDefinitionReason reason,
            Executable definition) {
        DiwanConsoleBadDefinitionException error =
                assertThrows(DiwanConsoleBadDefinitionException.class, definition);
        assertEquals(reason, error.reason());
        assertEquals(name, error.name());
    }
}
