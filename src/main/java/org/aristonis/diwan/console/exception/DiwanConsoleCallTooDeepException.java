// --- about start ---
// desc: Error for a command call that is nested too deep (code CALL_TOO_DEEP).
// outline: DiwanConsoleCallTooDeepException (command, limit)
// --- about end ---
package org.aristonis.diwan.console.exception;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;
import org.aristonis.diwan.console.DiwanConsoleErrorCode;
import org.aristonis.diwan.console.DiwanConsoleException;

/**
 * A command call is nested deeper than the kernel allows.
 *
 * <p>Carries {@link DiwanConsoleErrorCode#CALL_TOO_DEEP}; the context keys {@code command} and
 * {@code limit} hold what the readers return. There is no cause.
 */
public final class DiwanConsoleCallTooDeepException extends DiwanConsoleException {

    private static final long serialVersionUID = 1L;

    private static final String COMMAND = "command";
    private static final String LIMIT = "limit";

    /**
     * Creates the error for one refused call.
     *
     * @param command the name of the refused command, already checked by the caller as safe to
     *     show; the empty text when it may not be written
     * @param limit the number of levels the kernel allows, which the message names
     * @throws NullPointerException if {@code command} is {@code null}
     */
    public DiwanConsoleCallTooDeepException(String command, int limit) {
        super(
                DiwanConsoleErrorCode.CALL_TOO_DEEP,
                messageOf(command, limit),
                contextOf(command, limit));
    }

    /**
     * Returns the name of the refused command.
     *
     * @return the name, or the empty text when it may not be written
     */
    public String command() {
        return (String) context().get(COMMAND);
    }

    /**
     * Returns the number of levels the kernel allows.
     *
     * @return the limit in force when the call was refused
     */
    public int limit() {
        return (Integer) context().get(LIMIT);
    }

    private static String messageOf(String command, int limit) {
        Objects.requireNonNull(command, COMMAND);
        String call = command.isEmpty() ? "the call" : "the call of command " + command;
        return call + " is deeper than the limit of " + limit + " levels";
    }

    private static Map<String, Object> contextOf(String command, int limit) {
        Map<String, Object> map = new LinkedHashMap<>();
        map.put(COMMAND, command);
        map.put(LIMIT, limit);
        return map;
    }
}
