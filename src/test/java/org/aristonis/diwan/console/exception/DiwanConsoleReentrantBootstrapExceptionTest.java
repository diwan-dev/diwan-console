// --- about start ---
// desc: Tests DiwanConsoleReentrantBootstrapException: code, empty context, message and serial
//   form.
// --- about end ---
package org.aristonis.diwan.console.exception;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.util.Map;
import org.aristonis.diwan.console.DiwanConsoleErrorCode;
import org.junit.jupiter.api.Test;

class DiwanConsoleReentrantBootstrapExceptionTest {

    private static final String MESSAGE =
            "diwan.console.REENTRANT_BOOTSTRAP: a start step must not call the kernel";

    @Test
    void carriesCodeEmptyContextMessageAndNoCause() {
        DiwanConsoleReentrantBootstrapException error =
                new DiwanConsoleReentrantBootstrapException();

        assertEquals(DiwanConsoleErrorCode.REENTRANT_BOOTSTRAP, error.errorCode());
        assertEquals(Map.of(), error.context());
        assertEquals(MESSAGE, error.getMessage());
        assertNull(error.getCause());
    }

    @Test
    void serialFormKeepsCodeContextAndMessage() throws Exception {
        DiwanConsoleReentrantBootstrapException copy =
                SerialRoundTrip.copyOf(
                        new DiwanConsoleReentrantBootstrapException(),
                        DiwanConsoleReentrantBootstrapException.class);

        assertEquals(DiwanConsoleErrorCode.REENTRANT_BOOTSTRAP, copy.errorCode());
        assertEquals(Map.of(), copy.context());
        assertEquals(MESSAGE, copy.getMessage());
    }
}
