// --- about start ---
// desc: The reasons a command, input, question or kernel definition can be wrong (code
//   BAD_DEFINITION).
// outline: BadDefinitionReason
// --- about end ---
package org.aristonis.diwan.console.exception;

/**
 * What is wrong with the definition of a command, of one of its inputs, of a question or of a
 * kernel.
 *
 * <p>More reasons can be added, so a {@code switch} over this enum needs a default branch.
 */
public enum BadDefinitionReason {

    /** A name does not have the allowed form. */
    BAD_NAME,

    /** The short name of an option does not have the allowed form. */
    BAD_SHORT_NAME,

    /** Two inputs of one command have the same name. */
    DUPLICATE_INPUT,

    /** Two options of one command have the same short name. */
    DUPLICATE_SHORT_NAME,

    /** An alias repeats a name of the command. */
    DUPLICATE_ALIAS,

    /** An argument follows a list argument. */
    LIST_NOT_LAST,

    /** A required argument follows one that can be left out. */
    REQUIRED_AFTER_OPTIONAL,

    /** A default value is {@code null}. */
    NULL_DEFAULT,

    /** The constants of a choice do not give a usable set of words. */
    BAD_CHOICE,

    /** A name is kept for the library. */
    RESERVED_NAME,

    /** The short name of an option is kept for the library. */
    RESERVED_SHORT_NAME,

    /** An input that the command does not declare is asked for. */
    UNKNOWN_INPUT,

    /** The default command of a kernel is not a name of any of its commands. */
    UNKNOWN_DEFAULT_COMMAND,

    /** A kernel without the built-in commands is given no default command. */
    MISSING_DEFAULT_COMMAND,

    /** The default of a choice input is not one of the offered constants. */
    DEFAULT_NOT_OFFERED,

    /** The choices of a question do not give a usable list of labels. */
    BAD_CHOICE_LIST,

    /** An argument that is not required is given a question. */
    QUESTION_NOT_ALLOWED
}
