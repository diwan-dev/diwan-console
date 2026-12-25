// --- about start ---
// desc: Test helper that checks no text form of an error holds a secret.
// outline: LeakChecks, assertHoldsNowhere, assertAbsent
// --- about end ---
package org.aristonis.diwan.console.internal;

import static org.junit.jupiter.api.Assertions.assertFalse;

import java.io.PrintWriter;
import java.io.StringWriter;
import org.aristonis.diwan.contracts.error.DiwanException;

/**
 * Gives the tests one shared list of the places where an error could show what it must not.
 */
public final class LeakChecks {

    private LeakChecks() {
    }

    /**
     * Asserts that no secret is in the stack trace, the messages, the text form or the context of
     * an error, of any of its causes or of any suppressed error.
     *
     * @param error the error to check
     * @param secrets the texts that must not appear
     */
    public static void assertHoldsNowhere(Throwable error, String... secrets) {
        StringWriter trace = new StringWriter();
        error.printStackTrace(new PrintWriter(trace, true));
        assertAbsent(trace.toString(), secrets);
        assertAbsent(String.valueOf(error.getMessage()), secrets);
        assertAbsent(String.valueOf(error.getLocalizedMessage()), secrets);
        assertAbsent(error.toString(), secrets);
        if (error instanceof DiwanException diwan) {
            assertAbsent(diwan.context().toString(), secrets);
        }
        if (error.getCause() != null) {
            assertHoldsNowhere(error.getCause(), secrets);
        }
        for (Throwable suppressed : error.getSuppressed()) {
            assertHoldsNowhere(suppressed, secrets);
        }
    }

    private static void assertAbsent(String text, String[] secrets) {
        for (String secret : secrets) {
            assertFalse(text.contains(secret), text);
        }
    }
}
