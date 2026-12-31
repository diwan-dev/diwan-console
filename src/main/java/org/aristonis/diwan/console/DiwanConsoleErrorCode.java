// --- about start ---
// desc: Error codes of the console package (namespace diwan.console), each with its kind and
//   context keys.
// --- about end ---
package org.aristonis.diwan.console;

import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.Set;
import org.aristonis.diwan.contracts.error.ErrorCode;
import org.aristonis.diwan.contracts.error.ErrorKind;

/**
 * The error codes of the console package, in the {@code diwan.console} namespace.
 *
 * <p>A full code reads {@code diwan.console.WRONG_INPUT} and so on. A shipped code never changes
 * its name, kind or context keys. More codes can be added, so a {@code switch} over this enum
 * needs a default branch.
 */
public enum DiwanConsoleErrorCode implements ErrorCode {

    /**
     * The words given to a command do not fit the inputs it declares.
     *
     * <p>Kind {@link ErrorKind#USAGE}; context keys {@code command} holds the command name,
     * {@code inputs} a list of declared input names that may be empty, {@code reason} what is
     * wrong, {@code position} the place of the word counted from 1, or 0 when an input is
     * missing, and {@code causeType} the class name of the failure of a value type, or the empty
     * text. No typed word is ever in the context.
     */
    WRONG_INPUT(ErrorKind.USAGE, "command", "inputs", "reason", "position", "causeType"),

    /**
     * A command, one of its inputs or a question is defined wrongly.
     *
     * <p>Kind {@link ErrorKind#USAGE}; context keys {@code name} holds the name at fault, or the
     * empty text when no name is at fault, and {@code reason} what is wrong with the definition.
     */
    BAD_DEFINITION(ErrorKind.USAGE, "name", "reason"),

    /**
     * A command chose to stop, which the caller handles as a normal case.
     *
     * <p>Kind {@link ErrorKind#DATA}; context key {@code command} holds the command name.
     */
    COMMAND_FAILED(ErrorKind.DATA, "command"),

    /**
     * No command has the asked name.
     *
     * <p>Kind {@link ErrorKind#USAGE}; context keys {@code command} holds the asked name, or the
     * empty text when it may not be written, and {@code reason} why no command was found.
     */
    UNKNOWN_COMMAND(ErrorKind.USAGE, "command", "reason"),

    /**
     * Two different commands claim the asked name, so neither runs under it.
     *
     * <p>Kind {@link ErrorKind#USAGE}; context keys {@code command} holds the contested name, or
     * the empty text when it may not be written, and {@code claimants} a list of the main names of
     * the commands that claim it, empty when the name may not be written.
     */
    CONTESTED_COMMAND(ErrorKind.USAGE, "command", "claimants"),

    /**
     * A command call is nested deeper than the kernel allows.
     *
     * <p>Kind {@link ErrorKind#USAGE}; context keys {@code command} holds the name of the refused
     * command, or the empty text when it may not be written, and {@code limit} the number of
     * levels the kernel allows.
     */
    CALL_TOO_DEEP(ErrorKind.USAGE, "command", "limit"),

    /**
     * A start step calls the kernel that is running it.
     *
     * <p>Kind {@link ErrorKind#USAGE}; no context keys.
     */
    REENTRANT_BOOTSTRAP(ErrorKind.USAGE),

    /**
     * A command needs an answer to a question and gets none.
     *
     * <p>Kind {@link ErrorKind#USAGE}; context keys {@code command} holds the command name, and
     * {@code reason} why there is no answer. No typed text is ever in the context.
     */
    NO_ANSWER(ErrorKind.USAGE, "command", "reason"),

    /**
     * A setting of the package is out of range, or a config file has another top key.
     *
     * <p>Kind {@link ErrorKind#CONFIG}; context key {@code key} holds the full config key. The
     * value that was read is never in the context.
     */
    INVALID_CONFIG(ErrorKind.CONFIG, "key"),

    /**
     * A hook around a command calls it in a way that is not allowed.
     *
     * <p>Kind {@link ErrorKind#USAGE}; context key {@code command} holds the main name of the
     * hooked command.
     */
    HOOK_MISUSE(ErrorKind.USAGE, "command");

    private static final String NAMESPACE = "diwan.console";

    private final ErrorKind kind;
    private final Set<String> contextKeys;

    DiwanConsoleErrorCode(ErrorKind kind, String... contextKeys) {
        this.kind = kind;
        this.contextKeys =
                Collections.unmodifiableSet(new LinkedHashSet<>(Arrays.asList(contextKeys)));
    }

    @Override
    public String namespace() {
        return NAMESPACE;
    }

    /**
     * Returns the constant name of this code.
     *
     * @return the constant name; never null
     */
    @Override
    public String caseName() {
        return name();
    }

    @Override
    public ErrorKind kind() {
        return kind;
    }

    @Override
    public Set<String> contextKeys() {
        return contextKeys;
    }
}
