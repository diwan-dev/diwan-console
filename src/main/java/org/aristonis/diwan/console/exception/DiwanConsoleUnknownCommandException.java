// --- about start ---
// desc: Error for a name that no command has (code UNKNOWN_COMMAND).
// outline: DiwanConsoleUnknownCommandException (command, reason)
// --- about end ---
package org.aristonis.diwan.console.exception;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;
import org.aristonis.diwan.console.DiwanConsoleErrorCode;
import org.aristonis.diwan.console.DiwanConsoleException;

/**
 * No command has the asked name.
 *
 * <p>Carries {@link DiwanConsoleErrorCode#UNKNOWN_COMMAND}; the context keys {@code command} and
 * {@code reason} hold what {@link #command()} and {@link #reason()} return. There is no cause.
 */
public final class DiwanConsoleUnknownCommandException extends DiwanConsoleException {

    private static final long serialVersionUID = 1L;

    private static final String COMMAND = "command";
    private static final String REASON = "reason";

    /**
     * Creates the error for one unknown name.
     *
     * @param command the asked name, already checked by the caller as safe to show; the empty
     *     text when it may not be written; the message shows it only for
     *     {@link UnknownCommandReason#NO_SUCH_COMMAND}
     * @param reason why no command was found
     * @throws NullPointerException if an argument is {@code null}
     */
    public DiwanConsoleUnknownCommandException(String command, UnknownCommandReason reason) {
        super(
                DiwanConsoleErrorCode.UNKNOWN_COMMAND,
                messageOf(command, reason),
                contextOf(command, reason));
    }

    /**
     * Returns the asked name.
     *
     * @return the name, or the empty text when it may not be written
     */
    public String command() {
        return (String) context().get(COMMAND);
    }

    /**
     * Returns why no command was found.
     *
     * @return the reason
     */
    public UnknownCommandReason reason() {
        return (UnknownCommandReason) context().get(REASON);
    }

    private static String messageOf(String command, UnknownCommandReason reason) {
        Objects.requireNonNull(command, COMMAND);
        return switch (Objects.requireNonNull(reason, REASON)) {
            case NO_SUCH_COMMAND ->
                    command.isEmpty() ? "unknown command" : "unknown command " + command;
            case FLAG_BEFORE_COMMAND -> "unknown command; flags stand after the command name";
            case NO_SUCH_GROUP -> "no command group with that name";
        };
    }

    private static Map<String, Object> contextOf(String command, UnknownCommandReason reason) {
        Map<String, Object> map = new LinkedHashMap<>();
        map.put(COMMAND, command);
        map.put(REASON, reason);
        return map;
    }
}
