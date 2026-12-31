// --- about start ---
// desc: Abstract root of every error the console package throws on purpose; each code has its own
//   subclass in the exception package.
// outline: DiwanConsoleException (one protected constructor)
// --- about end ---
package org.aristonis.diwan.console;

import java.util.Map;
import org.aristonis.diwan.contracts.error.DiwanException;

/**
 * Root of every error the console package throws on purpose.
 *
 * <p>The class is abstract and never thrown directly: each {@link DiwanConsoleErrorCode} has one
 * final subclass in {@code org.aristonis.diwan.console.exception}, and clients catch those classes
 * or this root. The error code and the context map come from {@link DiwanException}.
 *
 * <p>There is no constructor that takes a cause: the failure of client code may hold text that
 * was typed, so no console error keeps it.
 */
public abstract class DiwanConsoleException extends DiwanException {

    private static final long serialVersionUID = 1L;

    /**
     * Creates the exception without a cause.
     *
     * @param code the code that names the error
     * @param message the human-readable description, without typed words or values
     * @param context the values the code declares, keyed by name
     * @throws NullPointerException if an argument, a context key or a context value is
     *     {@code null}
     * @throws IllegalArgumentException if the context keys differ from the keys of {@code code}
     */
    protected DiwanConsoleException(
            DiwanConsoleErrorCode code, String message, Map<String, Object> context) {
        super(code, message, context);
    }
}
