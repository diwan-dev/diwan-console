// --- about start ---
// desc: Tests DiwanConsoleConfigException: code, key, context, message, null refusal and serial
//   form.
// --- about end ---
package org.aristonis.diwan.console.exception;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.Map;
import org.aristonis.diwan.console.DiwanConsoleErrorCode;
import org.junit.jupiter.api.Test;

class DiwanConsoleConfigExceptionTest {

    private static final String KEY = "console.stop_timeout";
    private static final String MESSAGE =
            "diwan.console.INVALID_CONFIG: config [console.stop_timeout] is out of range, or the"
                    + " config file has another top key";

    @Test
    void theConfigErrorHoldsTheKeyAndNoValue() {
        DiwanConsoleConfigException error = new DiwanConsoleConfigException(KEY);

        assertEquals(DiwanConsoleErrorCode.INVALID_CONFIG, error.errorCode());
        assertEquals(KEY, error.key());
        assertEquals(Map.of("key", KEY), error.context());
        assertEquals(MESSAGE, error.getMessage());
        assertNull(error.getCause());
    }

    @Test
    void aNullKeyIsRefused() {
        assertThrows(NullPointerException.class, () -> new DiwanConsoleConfigException(null));
    }

    @Test
    void serialFormKeepsCodeContextAndReader() throws Exception {
        DiwanConsoleConfigException original = new DiwanConsoleConfigException(KEY);

        DiwanConsoleConfigException copy =
                SerialRoundTrip.copyOf(original, DiwanConsoleConfigException.class);

        assertEquals(DiwanConsoleErrorCode.INVALID_CONFIG, copy.errorCode());
        assertEquals(KEY, copy.key());
        assertEquals(original.context(), copy.context());
        assertEquals(MESSAGE, copy.getMessage());
    }
}
