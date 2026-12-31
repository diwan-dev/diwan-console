// --- about start ---
// desc: Error for a hook that calls its command in a way that is not allowed (code HOOK_MISUSE).
// outline: DiwanConsoleHookMisuseException (command)
// --- about end ---
package org.aristonis.diwan.console.exception;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;
import org.aristonis.diwan.console.DiwanConsoleErrorCode;
import org.aristonis.diwan.console.DiwanConsoleException;

/**
 * A hook around a command calls it in a way that is not allowed.
 *
 * <p>Carries {@link DiwanConsoleErrorCode#HOOK_MISUSE}; the context key {@code command} holds
 * what {@link #command()} returns. Neither the message nor the context holds typed text, and
 * there is no cause.
 */
public final class DiwanConsoleHookMisuseException extends DiwanConsoleException {

    private static final long serialVersionUID = 1L;

    private static final String COMMAND = "command";

    /**
     * Creates the error for one refused call of a hooked command.
     *
     * @param command the main name of the hooked command
     * @throws NullPointerException if {@code command} is {@code null}
     */
    public DiwanConsoleHookMisuseException(String command) {
        super(DiwanConsoleErrorCode.HOOK_MISUSE, messageOf(command), contextOf(command));
    }

    /**
     * Returns the name of the hooked command.
     *
     * @return the main name of the command
     */
    public String command() {
        return (String) context().get(COMMAND);
    }

    private static String messageOf(String command) {
        Objects.requireNonNull(command, COMMAND);
        return "a hook may run command "
                + command
                + " at most once, on its own thread, with the run it got and before it returns";
    }

    private static Map<String, Object> contextOf(String command) {
        Map<String, Object> map = new LinkedHashMap<>();
        map.put(COMMAND, command);
        return map;
    }
}
