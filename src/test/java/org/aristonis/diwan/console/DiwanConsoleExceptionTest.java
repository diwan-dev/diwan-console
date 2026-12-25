// --- about start ---
// desc: Tests the abstract root exception: parents, abstract shape, no cause constructor and
//   context checks.
// --- about end ---
package org.aristonis.diwan.console;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.Constructor;
import java.lang.reflect.Modifier;
import java.util.Arrays;
import java.util.Map;
import org.aristonis.diwan.contracts.error.DiwanException;
import org.junit.jupiter.api.Test;

class DiwanConsoleExceptionTest {

    private static final class Probe extends DiwanConsoleException {

        private static final long serialVersionUID = 1L;

        Probe(DiwanConsoleErrorCode code, Map<String, Object> context) {
            super(code, "probe", context);
        }
    }

    @Test
    void rootIsAbstractDiwanException() {
        assertTrue(Modifier.isAbstract(DiwanConsoleException.class.getModifiers()));
        assertEquals(DiwanException.class, DiwanConsoleException.class.getSuperclass());
    }

    @Test
    void rootHasOneProtectedConstructorThatTakesNoCause() {
        Constructor<?>[] constructors = DiwanConsoleException.class.getDeclaredConstructors();

        assertEquals(1, constructors.length);
        assertTrue(Modifier.isProtected(constructors[0].getModifiers()));
        assertFalse(Arrays.asList(constructors[0].getParameterTypes()).contains(Throwable.class));
    }

    @Test
    void constructorKeepsCodeContextAndPrefixedMessage() {
        Probe error =
                new Probe(DiwanConsoleErrorCode.COMMAND_FAILED, Map.of("command", "migrate"));

        assertEquals(DiwanConsoleErrorCode.COMMAND_FAILED, error.errorCode());
        assertEquals(Map.of("command", "migrate"), error.context());
        assertEquals("diwan.console.COMMAND_FAILED: probe", error.getMessage());
        assertNull(error.getCause());
    }

    @Test
    void wrongContextKeySetIsRejected() {
        assertThrows(
                IllegalArgumentException.class,
                () -> new Probe(DiwanConsoleErrorCode.COMMAND_FAILED, Map.of("wrong", "x")));
    }
}
