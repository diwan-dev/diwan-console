// --- about start ---
// desc: Tests DiwanConsoleUnknownCommandException: code, context, the message of each reason,
//   null refusal and serial form.
// --- about end ---
package org.aristonis.diwan.console.exception;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.Map;
import org.aristonis.diwan.console.DiwanConsoleErrorCode;
import org.junit.jupiter.api.Test;

class DiwanConsoleUnknownCommandExceptionTest {

    private static final String PREFIX = "diwan.console.UNKNOWN_COMMAND: ";

    @Test
    void carriesCodeCommandReasonContextMessageAndNoCause() {
        DiwanConsoleUnknownCommandException error = unknown("users:prune");

        assertEquals(DiwanConsoleErrorCode.UNKNOWN_COMMAND, error.errorCode());
        assertEquals("users:prune", error.command());
        assertEquals(UnknownCommandReason.NO_SUCH_COMMAND, error.reason());
        assertEquals(
                Map.of("command", "users:prune", "reason", UnknownCommandReason.NO_SUCH_COMMAND),
                error.context());
        assertEquals(PREFIX + "unknown command users:prune", error.getMessage());
        assertNull(error.getCause());
    }

    @Test
    void theEmptyNameIsLeftOutOfTheMessage() {
        DiwanConsoleUnknownCommandException error = unknown("");

        assertEquals("", error.command());
        assertEquals(PREFIX + "unknown command", error.getMessage());
    }

    @Test
    void theOtherReasonsHaveTheirOwnMessages() {
        assertEquals(
                PREFIX + "unknown command; flags stand after the command name",
                new DiwanConsoleUnknownCommandException(
                        "", UnknownCommandReason.FLAG_BEFORE_COMMAND).getMessage());
        assertEquals(
                PREFIX + "no command group with that name",
                new DiwanConsoleUnknownCommandException("", UnknownCommandReason.NO_SUCH_GROUP)
                        .getMessage());
    }

    @Test
    void nullArgumentsAreRefused() {
        assertThrows(NullPointerException.class, () -> unknown(null));
        assertThrows(
                NullPointerException.class,
                () -> new DiwanConsoleUnknownCommandException("a", null));
    }

    @Test
    void serialFormKeepsCodeContextAndReaders() throws Exception {
        DiwanConsoleUnknownCommandException original = unknown("migrate");

        DiwanConsoleUnknownCommandException copy =
                SerialRoundTrip.copyOf(original, DiwanConsoleUnknownCommandException.class);

        assertEquals(DiwanConsoleErrorCode.UNKNOWN_COMMAND, copy.errorCode());
        assertEquals("migrate", copy.command());
        assertEquals(UnknownCommandReason.NO_SUCH_COMMAND, copy.reason());
        assertEquals(original.context(), copy.context());
        assertEquals(PREFIX + "unknown command migrate", copy.getMessage());
    }

    private static DiwanConsoleUnknownCommandException unknown(String command) {
        return new DiwanConsoleUnknownCommandException(
                command, UnknownCommandReason.NO_SUCH_COMMAND);
    }
}
