// --- about start ---
// desc: Wraps an exception without a Diwan code, for a caller from code (diwan.core UNKNOWN).
// outline: DiwanConsoleUnexpectedFailureException
// --- about end ---
package org.aristonis.diwan.console.internal.kernel;

import java.util.Collections;
import java.util.Objects;
import org.aristonis.diwan.contracts.error.DiwanCoreErrorCode;
import org.aristonis.diwan.contracts.error.DiwanException;

/**
 * An exception without a Diwan code ended a call from code.
 *
 * <p>Carries {@link DiwanCoreErrorCode#UNKNOWN}; the context key {@code causeType} holds the class
 * name of the cause. The cause is kept, and its text is not in the message.
 *
 * <p>The class is not exported: callers catch {@link DiwanException}.
 */
final class DiwanConsoleUnexpectedFailureException extends DiwanException {

    private static final long serialVersionUID = 1L;

    /**
     * Creates the wrapper of one exception.
     *
     * @param cause the exception to keep
     * @throws NullPointerException if {@code cause} is {@code null}
     */
    DiwanConsoleUnexpectedFailureException(Throwable cause) {
        super(
                DiwanCoreErrorCode.UNKNOWN,
                "an exception without a Diwan code ended the call",
                Collections.singletonMap(
                        "causeType", Objects.requireNonNull(cause, "cause").getClass().getName()),
                cause);
    }
}
