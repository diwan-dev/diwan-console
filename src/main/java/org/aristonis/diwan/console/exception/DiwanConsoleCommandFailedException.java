// --- about start ---
// desc: Error for a command that chose to stop (code COMMAND_FAILED).
// outline: DiwanConsoleCommandFailedException (command)
// --- about end ---
package org.aristonis.diwan.console.exception;

import java.util.LinkedHashMap;
import java.util.Map;
import org.aristonis.diwan.console.DiwanConsoleErrorCode;
import org.aristonis.diwan.console.DiwanConsoleException;

/**
 * A command chose to stop, which the caller handles as a normal case.
 *
 * <p>Carries {@link DiwanConsoleErrorCode#COMMAND_FAILED}; the context key {@code command} holds
 * the command name. The message is the text the command gave, so what it holds is up to the
 * command.
 */
public final class DiwanConsoleCommandFailedException extends DiwanConsoleException {

    private static final long serialVersionUID = 1L;

    private static final String COMMAND = "command";

    /**
     * Creates the error for a command that stops.
     *
     * @param command the name of the command
     * @param message why the command stops, used as given and never as a format
     * @throws NullPointerException if an argument is {@code null}
     */
    public DiwanConsoleCommandFailedException(String command, String message) {
        super(DiwanConsoleErrorCode.COMMAND_FAILED, message, contextOf(command));
    }

    /**
     * Returns the name of the command.
     *
     * @return the command name
     */
    public String command() {
        return (String) context().get(COMMAND);
    }

    private static Map<String, Object> contextOf(String command) {
        Map<String, Object> map = new LinkedHashMap<>();
        map.put(COMMAND, command);
        return map;
    }
}
