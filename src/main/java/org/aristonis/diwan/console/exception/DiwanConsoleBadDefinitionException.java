// --- about start ---
// desc: Error for a command, input, question or kernel that is defined wrongly (code
//   BAD_DEFINITION).
// outline: DiwanConsoleBadDefinitionException (name, reason)
// --- about end ---
package org.aristonis.diwan.console.exception;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;
import org.aristonis.diwan.console.DiwanConsoleErrorCode;
import org.aristonis.diwan.console.DiwanConsoleException;

/**
 * A command, one of its inputs, a question or a kernel is defined wrongly.
 *
 * <p>Carries {@link DiwanConsoleErrorCode#BAD_DEFINITION}; the context keys {@code name} and
 * {@code reason} hold what the readers return. The name may be shown, because the developer
 * wrote it.
 */
public final class DiwanConsoleBadDefinitionException extends DiwanConsoleException {

    private static final long serialVersionUID = 1L;

    private static final String NAME = "name";
    private static final String REASON = "reason";

    /**
     * Creates the error for one wrong definition.
     *
     * @param name the name at fault, as the developer wrote it, which is the enum class for
     *     {@link BadDefinitionReason#BAD_CHOICE}; the empty text for
     *     {@link BadDefinitionReason#MISSING_DEFAULT_COMMAND} and for a choice without a constant,
     *     which have no name at fault
     * @param reason what is wrong
     * @throws NullPointerException if an argument is {@code null}
     */
    public DiwanConsoleBadDefinitionException(String name, BadDefinitionReason reason) {
        super(
                DiwanConsoleErrorCode.BAD_DEFINITION,
                messageOf(name, reason),
                contextOf(name, reason));
    }

    /**
     * Returns the name at fault.
     *
     * @return the name, as the developer wrote it; empty when no name is at fault
     */
    public String name() {
        return (String) context().get(NAME);
    }

    /**
     * Returns what is wrong with the definition.
     *
     * @return the reason
     */
    public BadDefinitionReason reason() {
        return (BadDefinitionReason) context().get(REASON);
    }

    private static String messageOf(String name, BadDefinitionReason reason) {
        Objects.requireNonNull(name, NAME);
        return switch (Objects.requireNonNull(reason, REASON)) {
            case BAD_NAME -> "name " + name + " does not have the allowed form";
            case BAD_SHORT_NAME ->
                    "the short name of option " + name + " does not have the allowed form";
            case DUPLICATE_INPUT -> "input " + name + " is declared twice";
            case DUPLICATE_SHORT_NAME -> "short name " + name + " is used by two options";
            case DUPLICATE_ALIAS -> "alias " + name + " is already a name of the command";
            case LIST_NOT_LAST -> "list argument " + name + " must be the last argument";
            case REQUIRED_AFTER_OPTIONAL ->
                    "required argument " + name + " follows one that can be left out";
            case NULL_DEFAULT -> "the default of input " + name + " is null";
            case BAD_CHOICE -> (name.isEmpty() ? "a choice" : "the choice of " + name)
                    + " needs at least one constant, and for each a different word in the form of"
                    + " an input name";
            case RESERVED_NAME -> "name " + name + " is reserved";
            case RESERVED_SHORT_NAME -> "the short name of option " + name + " is reserved";
            case UNKNOWN_INPUT -> "input " + name + " is not declared by the command";
            case UNKNOWN_DEFAULT_COMMAND ->
                    "default command " + name + " is not a name of any command";
            case MISSING_DEFAULT_COMMAND ->
                    "a default command is needed when the built-in commands are off";
            case DEFAULT_NOT_OFFERED ->
                    "the default of " + name + " is not one of its choices";
            case BAD_CHOICE_LIST -> name + " needs at least one choice, and for each a different"
                    + " label on one line, without a comma when several can be chosen";
            case QUESTION_NOT_ALLOWED ->
                    "argument " + name + " is not required, so it cannot have a question";
        };
    }

    private static Map<String, Object> contextOf(String name, BadDefinitionReason reason) {
        Map<String, Object> map = new LinkedHashMap<>();
        map.put(NAME, name);
        map.put(REASON, reason);
        return map;
    }
}
