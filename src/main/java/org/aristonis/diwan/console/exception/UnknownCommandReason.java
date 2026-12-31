// --- about start ---
// desc: The reasons an asked name can be unknown (code UNKNOWN_COMMAND).
// outline: UnknownCommandReason
// --- about end ---
package org.aristonis.diwan.console.exception;

/**
 * Why an asked name leads to no command.
 *
 * <p>More reasons can be added, so a {@code switch} over this enum needs a default branch.
 */
public enum UnknownCommandReason {

    /** No command has the name. */
    NO_SUCH_COMMAND,

    /** A word that starts with a dash stands where the command name belongs. */
    FLAG_BEFORE_COMMAND,

    /** The list has no group of commands with the name. */
    NO_SUCH_GROUP
}
