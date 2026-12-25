// --- about start ---
// desc: The reasons a command's input can be wrong (code WRONG_INPUT).
// outline: WrongInputReason
// --- about end ---
package org.aristonis.diwan.console.exception;

/**
 * What is wrong with the words given to a command.
 *
 * <p>More reasons can be added, so a {@code switch} over this enum needs a default branch.
 */
public enum WrongInputReason {

    /** A word has the form of an option that the command does not declare. */
    UNKNOWN_OPTION,

    /** There are more arguments than the command takes. */
    TOO_MANY_ARGUMENTS,

    /** A required input is not given. */
    MISSING,

    /** An input that takes one value is given more than once. */
    REPEATED,

    /** A value is joined to an option that takes none. */
    VALUE_NOT_EXPECTED,

    /** An option that needs a value has none. */
    VALUE_MISSING,

    /** A value that starts with a dash is not joined to its option with an equals sign. */
    VALUE_NEEDS_EQUALS,

    /** Short options, or a short option and its value, are joined in one word. */
    JOINED_SHORT_OPTIONS,

    /** The value type of an input does not accept the value. */
    BAD_VALUE,

    /** A word holds the replacement character, so a character was lost before it arrived. */
    LOST_CHARACTER
}
