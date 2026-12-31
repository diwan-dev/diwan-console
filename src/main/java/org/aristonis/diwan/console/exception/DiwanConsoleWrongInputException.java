// --- about start ---
// desc: Error for words that do not fit the inputs of a command (code WRONG_INPUT).
// outline: DiwanConsoleWrongInputException (command, inputs, reason, position, causeType)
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
 * The words given to a command do not fit the inputs it declares.
 *
 * <p>Carries {@link DiwanConsoleErrorCode#WRONG_INPUT}; the context keys {@code command},
 * {@code inputs}, {@code reason}, {@code position} and {@code causeType} hold what the readers
 * return. The message and the context name declared things only, never a typed word or a value,
 * and there is no cause.
 */
public final class DiwanConsoleWrongInputException extends DiwanConsoleException {

    private static final long serialVersionUID = 1L;

    private static final String COMMAND = "command";
    private static final String INPUTS = "inputs";
    private static final String REASON = "reason";
    private static final String POSITION = "position";
    private static final String CAUSE_TYPE = "causeType";

    // Shown for every such word, because the message must not depend on what was typed.
    private static final String VALUE_HINT = "; to give it as an argument, "
            + "write -- after the options, then the word";

    /**
     * Creates the error for one wrong input. The list is copied.
     *
     * @param command the name of the command
     * @param inputs the declared names of the inputs at fault, in order; may be empty
     * @param reason what is wrong
     * @param position the place of the word among those after the command name, counted from 1,
     *     or 0 when an input is missing
     * @param causeType the class name of the failure of a value type, or the empty text
     * @param expected what the input accepts, shown in the message only, such as
     *     {@code integer} or the allowed words; the empty text for nothing to show
     * @throws NullPointerException if an argument or a list element is {@code null}
     */
    public DiwanConsoleWrongInputException(
            String command,
            List<String> inputs,
            WrongInputReason reason,
            int position,
            String causeType,
            String expected) {
        super(
                DiwanConsoleErrorCode.WRONG_INPUT,
                messageOf(inputs, reason, position, expected),
                contextOf(command, inputs, reason, position, causeType));
    }

    /**
     * Returns the name of the command.
     *
     * @return the command name
     */
    public String command() {
        return (String) context().get(COMMAND);
    }

    /**
     * Returns the declared names of the inputs at fault.
     *
     * @return an unmodifiable list in the order given; empty when no declared input is at fault
     */
    @SuppressWarnings("unchecked")
    public List<String> inputs() {
        return (List<String>) context().get(INPUTS);
    }

    /**
     * Returns what is wrong.
     *
     * @return the reason
     */
    public WrongInputReason reason() {
        return (WrongInputReason) context().get(REASON);
    }

    /**
     * Returns the place of the wrong word.
     *
     * @return the position among the words after the command name, counted from 1, or 0 when an
     *     input is missing
     */
    public int position() {
        return (Integer) context().get(POSITION);
    }

    /**
     * Returns the class name of the failure of a value type.
     *
     * @return the class name, or the empty text when no value type failed
     */
    public String causeType() {
        return (String) context().get(CAUSE_TYPE);
    }

    private static String messageOf(
            List<String> inputs,
            WrongInputReason reason,
            int position,
            String expected) {
        List<String> names = checkedCopy(inputs, INPUTS);
        Objects.requireNonNull(expected, "expected");
        String sentence = sentenceOf(Objects.requireNonNull(reason, REASON), names, position);
        return expected.isEmpty() ? sentence : sentence + "; expected: " + expected;
    }

    private static String sentenceOf(WrongInputReason reason, List<String> names, int position) {
        String input = names.isEmpty() ? "an input" : "input " + String.join(", ", names);
        String at = "at position " + position;
        return switch (reason) {
            case UNKNOWN_OPTION -> "unknown option " + at + VALUE_HINT;
            case TOO_MANY_ARGUMENTS -> "too many arguments, the first extra one is " + at;
            case MISSING -> "a required value is missing for " + input;
            case REPEATED -> input + " is given again " + at;
            case VALUE_NOT_EXPECTED -> input + " takes no value, but one is given " + at;
            case VALUE_MISSING ->
                    input + " " + at + " has no value; a value that starts with a dash is written as "
                            + equalsForm(names);
            case VALUE_NEEDS_EQUALS ->
                    "a value of " + input + " " + at + " starts with a dash, write it as "
                            + equalsForm(names);
            case JOINED_SHORT_OPTIONS ->
                    "the word " + at + " joins short options, give each one as its own word"
                            + VALUE_HINT;
            case BAD_VALUE -> input + " does not accept the value " + at;
            case LOST_CHARACTER -> "the word " + at + " holds a character that was lost";
        };
    }

    private static String equalsForm(List<String> names) {
        return "--" + (names.isEmpty() ? "name" : names.get(0)) + "=VALUE";
    }

    private static Map<String, Object> contextOf(
            String command,
            List<String> inputs,
            WrongInputReason reason,
            int position,
            String causeType) {
        Map<String, Object> map = new LinkedHashMap<>();
        map.put(COMMAND, Objects.requireNonNull(command, COMMAND));
        map.put(INPUTS, Collections.unmodifiableList(checkedCopy(inputs, INPUTS)));
        map.put(REASON, reason);
        map.put(POSITION, position);
        map.put(CAUSE_TYPE, Objects.requireNonNull(causeType, CAUSE_TYPE));
        return map;
    }

    private static List<String> checkedCopy(List<String> source, String name) {
        List<String> copy = new ArrayList<>(Objects.requireNonNull(source, name));
        for (String element : copy) {
            Objects.requireNonNull(element, name);
        }
        return copy;
    }
}
