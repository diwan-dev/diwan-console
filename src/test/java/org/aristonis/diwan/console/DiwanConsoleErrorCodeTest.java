// --- about start ---
// desc: Tests the console error codes: names, order, code strings, kinds and context keys.
// --- about end ---
package org.aristonis.diwan.console;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import org.aristonis.diwan.contracts.error.ErrorKind;
import org.junit.jupiter.api.Test;

class DiwanConsoleErrorCodeTest {

    @Test
    void codeStringsAreTheDocumentedOnesInOrder() {
        List<String> codes = new ArrayList<>();
        for (DiwanConsoleErrorCode code : DiwanConsoleErrorCode.values()) {
            codes.add(code.code());
        }

        assertEquals(
                List.of(
                        "diwan.console.WRONG_INPUT",
                        "diwan.console.BAD_DEFINITION",
                        "diwan.console.COMMAND_FAILED",
                        "diwan.console.UNKNOWN_COMMAND",
                        "diwan.console.CONTESTED_COMMAND",
                        "diwan.console.CALL_TOO_DEEP",
                        "diwan.console.REENTRANT_BOOTSTRAP",
                        "diwan.console.NO_ANSWER",
                        "diwan.console.INVALID_CONFIG",
                        "diwan.console.HOOK_MISUSE"),
                codes);
    }

    @Test
    void namespaceAndCaseNameMakeTheCode() {
        for (DiwanConsoleErrorCode code : DiwanConsoleErrorCode.values()) {
            assertEquals("diwan.console", code.namespace(), code.name());
            assertEquals(code.name(), code.caseName());
        }
    }

    @Test
    void kindsMatchTheDocumentedOnes() {
        assertEquals(ErrorKind.USAGE, DiwanConsoleErrorCode.WRONG_INPUT.kind());
        assertEquals(ErrorKind.USAGE, DiwanConsoleErrorCode.BAD_DEFINITION.kind());
        assertEquals(ErrorKind.DATA, DiwanConsoleErrorCode.COMMAND_FAILED.kind());
        assertEquals(ErrorKind.USAGE, DiwanConsoleErrorCode.UNKNOWN_COMMAND.kind());
        assertEquals(ErrorKind.USAGE, DiwanConsoleErrorCode.CONTESTED_COMMAND.kind());
        assertEquals(ErrorKind.USAGE, DiwanConsoleErrorCode.CALL_TOO_DEEP.kind());
        assertEquals(ErrorKind.USAGE, DiwanConsoleErrorCode.REENTRANT_BOOTSTRAP.kind());
        assertEquals(ErrorKind.USAGE, DiwanConsoleErrorCode.NO_ANSWER.kind());
        assertEquals(ErrorKind.CONFIG, DiwanConsoleErrorCode.INVALID_CONFIG.kind());
        assertEquals(ErrorKind.USAGE, DiwanConsoleErrorCode.HOOK_MISUSE.kind());
    }

    @Test
    void contextKeysListTheDocumentedKeysInOrder() {
        assertEquals(
                List.of("command", "inputs", "reason", "position", "causeType"),
                new ArrayList<>(DiwanConsoleErrorCode.WRONG_INPUT.contextKeys()));
        assertEquals(
                List.of("name", "reason"),
                new ArrayList<>(DiwanConsoleErrorCode.BAD_DEFINITION.contextKeys()));
        assertEquals(
                List.of("command"),
                new ArrayList<>(DiwanConsoleErrorCode.COMMAND_FAILED.contextKeys()));
        assertEquals(
                List.of("command", "reason"),
                new ArrayList<>(DiwanConsoleErrorCode.UNKNOWN_COMMAND.contextKeys()));
        assertEquals(
                List.of("command", "claimants"),
                new ArrayList<>(DiwanConsoleErrorCode.CONTESTED_COMMAND.contextKeys()));
        assertEquals(
                List.of("command", "limit"),
                new ArrayList<>(DiwanConsoleErrorCode.CALL_TOO_DEEP.contextKeys()));
        assertEquals(
                List.of(),
                new ArrayList<>(DiwanConsoleErrorCode.REENTRANT_BOOTSTRAP.contextKeys()));
        assertEquals(
                List.of("command", "reason"),
                new ArrayList<>(DiwanConsoleErrorCode.NO_ANSWER.contextKeys()));
        assertEquals(
                List.of("key"),
                new ArrayList<>(DiwanConsoleErrorCode.INVALID_CONFIG.contextKeys()));
        assertEquals(
                List.of("command"),
                new ArrayList<>(DiwanConsoleErrorCode.HOOK_MISUSE.contextKeys()));
    }

    @Test
    void contextKeysCannotBeChanged() {
        Set<String> keys = DiwanConsoleErrorCode.COMMAND_FAILED.contextKeys();
        assertEquals(Set.of("command"), keys);

        assertThrows(UnsupportedOperationException.class, () -> keys.add("extra"));
        assertThrows(UnsupportedOperationException.class, keys::clear);
    }
}
