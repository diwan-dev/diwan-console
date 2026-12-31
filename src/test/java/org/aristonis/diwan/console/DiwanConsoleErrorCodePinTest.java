// --- about start ---
// desc: Tests that DiwanConsoleErrorCode keeps every code of its shipped error code file.
// --- about end ---
package org.aristonis.diwan.console;

import java.io.InputStream;
import org.aristonis.diwan.contracts.testing.error.ErrorCodePin;
import org.junit.jupiter.api.Test;

class DiwanConsoleErrorCodePinTest {

    private static final String RESOURCE = "/org/aristonis/diwan/console/shipped-codes.txt";

    @Test
    void enumKeepsEveryShippedCode() {
        new ErrorCodePin(DiwanConsoleErrorCodePinTest::pin, RESOURCE, DiwanConsoleErrorCode.class)
                .verifyAll();
    }

    private static InputStream pin() {
        return DiwanConsoleErrorCodePinTest.class.getResourceAsStream(RESOURCE);
    }
}
