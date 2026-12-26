// --- about start ---
// desc: Error for a question that gets no answer (code NO_ANSWER).
// outline: DiwanConsoleNoAnswerException (command, reason)
// --- about end ---
package org.aristonis.diwan.console.exception;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;
import org.aristonis.diwan.console.DiwanConsoleErrorCode;
import org.aristonis.diwan.console.DiwanConsoleException;

/**
 * A command needs an answer to a question and gets none.
 *
 * <p>Carries {@link DiwanConsoleErrorCode#NO_ANSWER}; the context keys {@code command} and
 * {@code reason} hold what {@link #command()} and {@link #reason()} return. Neither the message
 * nor the context holds typed text, and there is no cause.
 */
public final class DiwanConsoleNoAnswerException extends DiwanConsoleException {

    private static final long serialVersionUID = 1L;

    private static final String COMMAND = "command";
    private static final String REASON = "reason";

    /**
     * Creates the error for one question without an answer.
     *
     * @param command the name of the command that asks
     * @param reason why there is no answer
     * @throws NullPointerException if an argument is {@code null}
     */
    public DiwanConsoleNoAnswerException(String command, NoAnswerReason reason) {
        super(
                DiwanConsoleErrorCode.NO_ANSWER,
                messageOf(command, reason),
                contextOf(command, reason));
    }

    /**
     * Returns the name of the command that asks.
     *
     * @return the command name
     */
    public String command() {
        return (String) context().get(COMMAND);
    }

    /**
     * Returns why there is no answer.
     *
     * @return the reason
     */
    public NoAnswerReason reason() {
        return (NoAnswerReason) context().get(REASON);
    }

    private static String messageOf(String command, NoAnswerReason reason) {
        Objects.requireNonNull(command, COMMAND);
        return switch (Objects.requireNonNull(reason, REASON)) {
            case NOBODY -> "command " + command + " needs an answer, but nobody can answer";
            case END_OF_INPUT ->
                    "command " + command + " needs an answer, but the input has ended";
            case INTERRUPTED -> "the question of command " + command + " was interrupted";
            case TRIES_USED ->
                    "command " + command + " got no valid answer in the allowed tries";
        };
    }

    private static Map<String, Object> contextOf(String command, NoAnswerReason reason) {
        Map<String, Object> map = new LinkedHashMap<>();
        map.put(COMMAND, command);
        map.put(REASON, reason);
        return map;
    }
}
