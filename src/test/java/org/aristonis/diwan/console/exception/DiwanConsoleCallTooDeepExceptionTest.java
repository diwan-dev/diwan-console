// --- about start ---
// desc: Tests DiwanConsoleCallTooDeepException: code, context, both messages with the given
//   limit, null refusal and serial form.
// --- about end ---
package org.aristonis.diwan.console.exception;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.Map;
import org.aristonis.diwan.console.DiwanConsoleErrorCode;
import org.junit.jupiter.api.Test;

class DiwanConsoleCallTooDeepExceptionTest {

    private static final String PREFIX = "diwan.console.CALL_TOO_DEEP: ";

    @Test
    void carriesCodeReadersContextMessageAndNoCause() {
        DiwanConsoleCallTooDeepException error =
                new DiwanConsoleCallTooDeepException("loop", 3);

        assertEquals(DiwanConsoleErrorCode.CALL_TOO_DEEP, error.errorCode());
        assertEquals("loop", error.command());
        assertEquals(3, error.limit());
        assertEquals(Map.of("command", "loop", "limit", 3), error.context());
        assertEquals(
                PREFIX + "the call of command loop is deeper than the limit of 3 levels",
                error.getMessage());
        assertNull(error.getCause());
    }

    @Test
    void theEmptyNameIsLeftOutOfTheMessage() {
        DiwanConsoleCallTooDeepException error = new DiwanConsoleCallTooDeepException("", 3);

        assertEquals("", error.command());
        assertEquals(
                PREFIX + "the call is deeper than the limit of 3 levels", error.getMessage());
    }

    @Test
    void nullCommandIsRefused() {
        assertThrows(
                NullPointerException.class,
                () -> new DiwanConsoleCallTooDeepException(null, 3));
    }

    @Test
    void serialFormKeepsCodeContextAndReaders() throws Exception {
        DiwanConsoleCallTooDeepException original =
                new DiwanConsoleCallTooDeepException("loop", 3);

        DiwanConsoleCallTooDeepException copy =
                SerialRoundTrip.copyOf(original, DiwanConsoleCallTooDeepException.class);

        assertEquals(DiwanConsoleErrorCode.CALL_TOO_DEEP, copy.errorCode());
        assertEquals("loop", copy.command());
        assertEquals(3, copy.limit());
        assertEquals(original.getMessage(), copy.getMessage());
    }
}
