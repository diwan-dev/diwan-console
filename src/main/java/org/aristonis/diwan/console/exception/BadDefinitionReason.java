// --- about start ---
// desc: The reasons a command or input definition can be wrong (code BAD_DEFINITION).
// outline: BadDefinitionReason
// --- about end ---
package org.aristonis.diwan.console.exception;

/**
 * What is wrong with the definition of a command or of one of its inputs.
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
    UNKNOWN_INPUT
}
