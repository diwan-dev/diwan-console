// --- about start ---
// desc: Tests DiwanConsoleBadDefinitionException: readers, one message per reason, null refusal
//   and serial form.
// --- about end ---
package org.aristonis.diwan.console.exception;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.EnumMap;
import java.util.Map;
import java.util.Set;
import org.aristonis.diwan.console.DiwanConsoleErrorCode;
import org.junit.jupiter.api.Test;

class DiwanConsoleBadDefinitionExceptionTest {

    private static final String PREFIX = "diwan.console.BAD_DEFINITION: ";

    @Test
    void carriesCodeReadersContextAndNoCause() {
        DiwanConsoleBadDefinitionException error =
                new DiwanConsoleBadDefinitionException("Days", BadDefinitionReason.BAD_NAME);

        assertEquals(BadDefinitionReason.BAD_NAME, error.reason());
        assertEquals("Days", error.name());
        assertEquals(DiwanConsoleErrorCode.BAD_DEFINITION, error.errorCode());
        assertEquals("{name=Days, reason=BAD_NAME}", error.context().toString());
        assertNull(error.getCause());
    }

    @Test
    void everyReasonHasItsOwnSentence() {
        Map<BadDefinitionReason, String> sentences = new EnumMap<>(BadDefinitionReason.class);
        sentences.put(BadDefinitionReason.BAD_NAME, "name x does not have the allowed form");
        sentences.put(
                BadDefinitionReason.BAD_SHORT_NAME,
                "the short name of option x does not have the allowed form");
        sentences.put(BadDefinitionReason.DUPLICATE_INPUT, "input x is declared twice");
        sentences.put(
                BadDefinitionReason.DUPLICATE_SHORT_NAME, "short name x is used by two options");
        sentences.put(
                BadDefinitionReason.DUPLICATE_ALIAS, "alias x is already a name of the command");
        sentences.put(
                BadDefinitionReason.LIST_NOT_LAST, "list argument x must be the last argument");
        sentences.put(
                BadDefinitionReason.REQUIRED_AFTER_OPTIONAL,
                "required argument x follows one that can be left out");
        sentences.put(BadDefinitionReason.NULL_DEFAULT, "the default of input x is null");
        sentences.put(
                BadDefinitionReason.BAD_CHOICE,
                "the choice of x needs at least one constant, and for each a different word in the"
                        + " form of an input name");
        sentences.put(BadDefinitionReason.RESERVED_NAME, "name x is reserved");
        sentences.put(
                BadDefinitionReason.RESERVED_SHORT_NAME,
                "the short name of option x is reserved");
        sentences.put(
                BadDefinitionReason.UNKNOWN_INPUT, "input x is not declared by the command");
        sentences.put(
                BadDefinitionReason.UNKNOWN_DEFAULT_COMMAND,
                "default command x is not a name of any command");
        sentences.put(
                BadDefinitionReason.MISSING_DEFAULT_COMMAND,
                "a default command is needed when the built-in commands are off");
        sentences.put(
                BadDefinitionReason.DEFAULT_NOT_OFFERED,
                "the default of x is not one of its choices");
        sentences.put(
                BadDefinitionReason.BAD_CHOICE_LIST,
                "x needs at least one choice, and for each a different label on one line,"
                        + " without a comma when several can be chosen");
        sentences.put(
                BadDefinitionReason.QUESTION_NOT_ALLOWED,
                "argument x is not required, so it cannot have a question");
        assertEquals(Set.of(BadDefinitionReason.values()), sentences.keySet());

        for (Map.Entry<BadDefinitionReason, String> entry : sentences.entrySet()) {
            DiwanConsoleBadDefinitionException error =
                    new DiwanConsoleBadDefinitionException("x", entry.getKey());

            assertEquals(entry.getKey(), error.reason());
            assertEquals(PREFIX + entry.getValue(), error.getMessage());
        }
    }

    @Test
    void missingDefaultCommandTakesTheEmptyName() {
        DiwanConsoleBadDefinitionException error =
                new DiwanConsoleBadDefinitionException(
                        "", BadDefinitionReason.MISSING_DEFAULT_COMMAND);

        assertEquals("", error.name());
        assertEquals("{name=, reason=MISSING_DEFAULT_COMMAND}", error.context().toString());
        assertEquals(
                PREFIX + "a default command is needed when the built-in commands are off",
                error.getMessage());
    }

    @Test
    void aChoiceWithoutAConstantTakesTheEmptyName() {
        DiwanConsoleBadDefinitionException error =
                new DiwanConsoleBadDefinitionException("", BadDefinitionReason.BAD_CHOICE);

        assertEquals(
                PREFIX + "a choice needs at least one constant, and for each a different word in"
                        + " the form of an input name",
                error.getMessage());
    }

    @Test
    void nullArgumentsAreRefused() {
        assertThrows(
                NullPointerException.class,
                () -> new DiwanConsoleBadDefinitionException(null, BadDefinitionReason.BAD_NAME));
        assertThrows(
                NullPointerException.class,
                () -> new DiwanConsoleBadDefinitionException("x", null));
    }

    @Test
    void serialFormKeepsCodeContextAndReaders() throws Exception {
        DiwanConsoleBadDefinitionException original =
                new DiwanConsoleBadDefinitionException("days", BadDefinitionReason.NULL_DEFAULT);

        DiwanConsoleBadDefinitionException copy =
                SerialRoundTrip.copyOf(original, DiwanConsoleBadDefinitionException.class);

        assertEquals(BadDefinitionReason.NULL_DEFAULT, copy.reason());
        assertEquals("days", copy.name());
        assertEquals(DiwanConsoleErrorCode.BAD_DEFINITION, copy.errorCode());
        assertEquals("{name=days, reason=NULL_DEFAULT}", copy.context().toString());
    }
}
