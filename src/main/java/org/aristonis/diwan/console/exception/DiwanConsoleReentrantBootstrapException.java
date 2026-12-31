// --- about start ---
// desc: Error for a start step that calls its own kernel (code REENTRANT_BOOTSTRAP).
// outline: DiwanConsoleReentrantBootstrapException
// --- about end ---
package org.aristonis.diwan.console.exception;

import java.util.LinkedHashMap;
import org.aristonis.diwan.console.DiwanConsoleErrorCode;
import org.aristonis.diwan.console.DiwanConsoleException;

/**
 * A start step calls the kernel that is running it.
 *
 * <p>Carries {@link DiwanConsoleErrorCode#REENTRANT_BOOTSTRAP}; the context is empty and there is
 * no cause.
 */
public final class DiwanConsoleReentrantBootstrapException extends DiwanConsoleException {

    private static final long serialVersionUID = 1L;

    /** Creates the error. */
    public DiwanConsoleReentrantBootstrapException() {
        super(
                DiwanConsoleErrorCode.REENTRANT_BOOTSTRAP,
                "a start step must not call the kernel",
                new LinkedHashMap<>());
    }
}
