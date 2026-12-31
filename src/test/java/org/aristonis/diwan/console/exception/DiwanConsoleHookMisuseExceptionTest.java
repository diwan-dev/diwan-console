// --- about start ---
// desc: Tests DiwanConsoleHookMisuseException: code, context, message, null refusal and serial
//   form.
// --- about end ---
package org.aristonis.diwan.console.exception;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.Map;
import org.aristonis.diwan.console.DiwanConsoleErrorCode;
import org.junit.jupiter.api.Test;

class DiwanConsoleHookMisuseExceptionTest {

    private static final String MESSAGE =
            "diwan.console.HOOK_MISUSE: a hook may run command x at most once, on its own thread,"
                    + " with the run it got and before it returns";

    @Test
    void carriesCodeReaderContextMessageAndNoCause() {
        DiwanConsoleHookMisuseException error = new DiwanConsoleHookMisuseException("x");

        assertEquals(DiwanConsoleErrorCode.HOOK_MISUSE, error.errorCode());
        assertEquals("x", error.command());
        assertEquals(Map.of("command", "x"), error.context());
        assertEquals(MESSAGE, error.getMessage());
        assertNull(error.getCause());
    }

    @Test
    void nullCommandIsRefused() {
        assertThrows(
                NullPointerException.class, () -> new DiwanConsoleHookMisuseException(null));
    }

    @Test
    void serialFormKeepsCodeContextAndReader() throws Exception {
        DiwanConsoleHookMisuseException original = new DiwanConsoleHookMisuseException("x");

        DiwanConsoleHookMisuseException copy =
                SerialRoundTrip.copyOf(original, DiwanConsoleHookMisuseException.class);

        assertEquals(DiwanConsoleErrorCode.HOOK_MISUSE, copy.errorCode());
        assertEquals("x", copy.command());
        assertEquals(original.getMessage(), copy.getMessage());
    }
}
