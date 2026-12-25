// --- about start ---
// desc: Error for a name that two different commands claim (code CONTESTED_COMMAND).
// outline: DiwanConsoleContestedCommandException (command, claimants)
// --- about end ---
package org.aristonis.diwan.console.exception;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import org.aristonis.diwan.console.DiwanConsoleErrorCode;
import org.aristonis.diwan.console.DiwanConsoleException;

/**
 * Two different commands claim the asked name, so neither runs under it.
 *
 * <p>Carries {@link DiwanConsoleErrorCode#CONTESTED_COMMAND}; the context keys {@code command} and
 * {@code claimants} hold what {@link #command()} and {@link #claimants()} return. There is no
 * cause.
 */
public final class DiwanConsoleContestedCommandException extends DiwanConsoleException {

    private static final long serialVersionUID = 1L;

    private static final String COMMAND = "command";
    private static final String CLAIMANTS = "claimants";

    /**
     * Creates the error for one contested name. The list is copied.
     *
     * @param command the contested name, already checked by the caller as safe to show; the
     *     empty text when it may not be written
     * @param claimants the main names of the commands that claim the name, in registration order;
     *     empty when the name may not be written
     * @param pointToCheck whether the message tells the reader to run {@code console:check};
     *     {@code false} when that command cannot be run
     * @throws NullPointerException if {@code command}, {@code claimants} or an element of it is
     *     {@code null}
     */
    public DiwanConsoleContestedCommandException(
            String command, List<String> claimants, boolean pointToCheck) {
        super(
                DiwanConsoleErrorCode.CONTESTED_COMMAND,
                messageOf(command, claimants, pointToCheck),
                contextOf(command, claimants));
    }

    /**
     * Returns the contested name.
     *
     * @return the name, or the empty text when it may not be written
     */
    public String command() {
        return (String) context().get(COMMAND);
    }

    /**
     * Returns the commands that claim the name.
     *
     * @return the main names of the commands in registration order, unmodifiable; empty when the
     *     name may not be written
     */
    @SuppressWarnings("unchecked")
    public List<String> claimants() {
        return (List<String>) context().get(CLAIMANTS);
    }

    private static String messageOf(
            String command, List<String> claimants, boolean pointToCheck) {
        Objects.requireNonNull(command, COMMAND);
        List<String> names = checkedCopy(claimants);
        StringBuilder sentence = new StringBuilder("more than one command claims ");
        if (command.isEmpty()) {
            sentence.append("that name");
        } else {
            sentence.append("the name ").append(command);
            if (!names.isEmpty()) {
                sentence.append(": ").append(String.join(", ", names));
            }
        }
        if (pointToCheck) {
            sentence.append("; run console:check for details");
        }
        return sentence.toString();
    }

    private static Map<String, Object> contextOf(String command, List<String> claimants) {
        Map<String, Object> map = new LinkedHashMap<>();
        map.put(COMMAND, command);
        map.put(CLAIMANTS, Collections.unmodifiableList(checkedCopy(claimants)));
        return map;
    }

    private static List<String> checkedCopy(List<String> claimants) {
        List<String> copy = new ArrayList<>(Objects.requireNonNull(claimants, CLAIMANTS));
        for (String name : copy) {
            Objects.requireNonNull(name, CLAIMANTS);
        }
        return copy;
    }
}
