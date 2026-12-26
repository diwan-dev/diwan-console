// --- about start ---
// desc: Tests DiwanConsoleNoAnswerException: code, context, the message of each reason, null
//   refusal and serial form.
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

class DiwanConsoleNoAnswerExceptionTest {

    private static final String PREFIX = "diwan.console.NO_ANSWER: ";

    @Test
    void carriesCodeCommandReasonContextAndNoCause() {
        DiwanConsoleNoAnswerException error =
                new DiwanConsoleNoAnswerException("users:prune", NoAnswerReason.NOBODY);

        assertEquals(DiwanConsoleErrorCode.NO_ANSWER, error.errorCode());
        assertEquals("users:prune", error.command());
        assertEquals(NoAnswerReason.NOBODY, error.reason());
        assertEquals(
                Map.of("command", "users:prune", "reason", NoAnswerReason.NOBODY),
                error.context());
        assertNull(error.getCause());
    }

    @Test
    void eachReasonHasItsOwnMessageAndNamesTheCommand() {
        Map<NoAnswerReason, String> sentences = new EnumMap<>(NoAnswerReason.class);
        sentences.put(
                NoAnswerReason.NOBODY, "command wipe needs an answer, but nobody can answer");
        sentences.put(
                NoAnswerReason.END_OF_INPUT,
                "command wipe needs an answer, but the input has ended");
        sentences.put(
                NoAnswerReason.INTERRUPTED, "the question of command wipe was interrupted");
        sentences.put(
                NoAnswerReason.TRIES_USED,
                "command wipe got no valid answer in the allowed tries");
        assertEquals(Set.of(NoAnswerReason.values()), sentences.keySet());

        for (Map.Entry<NoAnswerReason, String> entry : sentences.entrySet()) {
            DiwanConsoleNoAnswerException error =
                    new DiwanConsoleNoAnswerException("wipe", entry.getKey());

            assertEquals(entry.getKey(), error.reason());
            assertEquals(PREFIX + entry.getValue(), error.getMessage());
        }
    }

    @Test
    void nullArgumentsAreRefused() {
        assertThrows(
                NullPointerException.class,
                () -> new DiwanConsoleNoAnswerException(null, NoAnswerReason.NOBODY));
        assertThrows(
                NullPointerException.class,
                () -> new DiwanConsoleNoAnswerException("wipe", null));
    }

    @Test
    void serialFormKeepsCodeContextAndReaders() throws Exception {
        DiwanConsoleNoAnswerException original =
                new DiwanConsoleNoAnswerException("wipe", NoAnswerReason.TRIES_USED);

        DiwanConsoleNoAnswerException copy =
                SerialRoundTrip.copyOf(original, DiwanConsoleNoAnswerException.class);

        assertEquals(DiwanConsoleErrorCode.NO_ANSWER, copy.errorCode());
        assertEquals("wipe", copy.command());
        assertEquals(NoAnswerReason.TRIES_USED, copy.reason());
        assertEquals(original.context(), copy.context());
        assertEquals(original.getMessage(), copy.getMessage());
    }
}
