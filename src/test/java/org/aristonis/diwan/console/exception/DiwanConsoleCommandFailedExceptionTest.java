// --- about start ---
// desc: Tests DiwanConsoleCommandFailedException: code, context, message as given, null refusal
//   and serial form.
// --- about end ---
package org.aristonis.diwan.console.exception;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.Map;
import org.aristonis.diwan.console.DiwanConsoleErrorCode;
import org.junit.jupiter.api.Test;

class DiwanConsoleCommandFailedExceptionTest {

    @Test
    void carriesCodeCommandContextAndNoCause() {
        DiwanConsoleCommandFailedException error =
                new DiwanConsoleCommandFailedException("migrate", "nothing to migrate");

        assertEquals(DiwanConsoleErrorCode.COMMAND_FAILED, error.errorCode());
        assertEquals("migrate", error.command());
        assertEquals(Map.of("command", "migrate"), error.context());
        assertEquals("diwan.console.COMMAND_FAILED: nothing to migrate", error.getMessage());
        assertNull(error.getCause());
    }

    @Test
    void theMessageIsNeverUsedAsAFormat() {
        DiwanConsoleCommandFailedException error =
                new DiwanConsoleCommandFailedException("migrate", "100% %s");

        assertEquals("diwan.console.COMMAND_FAILED: 100% %s", error.getMessage());
    }

    @Test
    void nullArgumentsAreRefused() {
        assertThrows(
                NullPointerException.class,
                () -> new DiwanConsoleCommandFailedException(null, "m"));
        assertThrows(
                NullPointerException.class,
                () -> new DiwanConsoleCommandFailedException("migrate", null));
    }

    @Test
    void serialFormKeepsCodeContextAndReaders() throws Exception {
        DiwanConsoleCommandFailedException original =
                new DiwanConsoleCommandFailedException("migrate", "stop");

        DiwanConsoleCommandFailedException copy =
                SerialRoundTrip.copyOf(original, DiwanConsoleCommandFailedException.class);

        assertEquals(DiwanConsoleErrorCode.COMMAND_FAILED, copy.errorCode());
        assertEquals("migrate", copy.command());
        assertEquals(Map.of("command", "migrate"), copy.context());
        assertEquals("diwan.console.COMMAND_FAILED: stop", copy.getMessage());
    }
}
