// --- about start ---
// desc: Tests DiwanConsoleContestedCommandException: code, context, the messages with and
//   without the hint to the check, null refusal and serial form.
// --- about end ---
package org.aristonis.diwan.console.exception;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.aristonis.diwan.console.DiwanConsoleErrorCode;
import org.aristonis.diwan.console.internal.ListChecks;
import org.junit.jupiter.api.Test;

class DiwanConsoleContestedCommandExceptionTest {

    private static final String PREFIX = "diwan.console.CONTESTED_COMMAND: ";

    private static final List<String> CLAIMANTS = List.of("db:seed", "data:load");

    @Test
    void carriesCodeCommandClaimantsContextAndNoCause() {
        DiwanConsoleContestedCommandException error = contested(false);

        assertEquals(DiwanConsoleErrorCode.CONTESTED_COMMAND, error.errorCode());
        assertEquals("db:seed", error.command());
        assertEquals(CLAIMANTS, error.claimants());
        assertEquals(Map.of("command", "db:seed", "claimants", CLAIMANTS), error.context());
        assertEquals(
                PREFIX + "more than one command claims the name db:seed: db:seed, data:load",
                error.getMessage());
        assertNull(error.getCause());
    }

    @Test
    void theMessagePointsToTheCheckOnlyWhenAsked() {
        assertEquals(
                PREFIX + "more than one command claims the name db:seed: db:seed, data:load;"
                        + " run console:check for details",
                contested(true).getMessage());
    }

    @Test
    void theClaimantsAreCopiedAndCannotBeChanged() {
        List<String> given = new ArrayList<>(CLAIMANTS);
        DiwanConsoleContestedCommandException error =
                new DiwanConsoleContestedCommandException("db:seed", given, true);

        given.add("later");

        assertEquals(CLAIMANTS, error.claimants());
        ListChecks.assertRefusesEveryChange(error.claimants(), "db:seed");
    }

    @Test
    void theEmptyNameIsLeftOutOfTheMessage() {
        assertEquals(
                PREFIX + "more than one command claims that name",
                new DiwanConsoleContestedCommandException("", List.of(), false).getMessage());
        assertEquals(
                PREFIX + "more than one command claims that name; run console:check for"
                        + " details",
                new DiwanConsoleContestedCommandException("", List.of(), true).getMessage());
    }

    @Test
    void nullArgumentsAreRefused() {
        List<String> withNull = new ArrayList<>();
        withNull.add(null);

        assertThrows(
                NullPointerException.class,
                () -> new DiwanConsoleContestedCommandException(null, CLAIMANTS, true));
        assertThrows(
                NullPointerException.class,
                () -> new DiwanConsoleContestedCommandException("db:seed", null, true));
        assertThrows(
                NullPointerException.class,
                () -> new DiwanConsoleContestedCommandException("db:seed", withNull, true));
    }

    @Test
    void serialFormKeepsCodeContextAndReaders() throws Exception {
        DiwanConsoleContestedCommandException original = contested(true);

        DiwanConsoleContestedCommandException copy =
                SerialRoundTrip.copyOf(original, DiwanConsoleContestedCommandException.class);

        assertEquals(DiwanConsoleErrorCode.CONTESTED_COMMAND, copy.errorCode());
        assertEquals("db:seed", copy.command());
        assertEquals(CLAIMANTS, copy.claimants());
        assertEquals(original.context(), copy.context());
        assertEquals(original.getMessage(), copy.getMessage());
    }

    private static DiwanConsoleContestedCommandException contested(boolean pointToCheck) {
        return new DiwanConsoleContestedCommandException("db:seed", CLAIMANTS, pointToCheck);
    }
}
