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
     * A command or one of its inputs is defined wrongly.
     *
     * <p>Kind {@link ErrorKind#USAGE}; context keys {@code name} holds the name at fault and
     * {@code reason} what is wrong with the definition.
     */
    BAD_DEFINITION(ErrorKind.USAGE, "name", "reason"),

    /**
     * A command chose to stop, which the caller handles as a normal case.
     *
     * <p>Kind {@link ErrorKind#DATA}; context key {@code command} holds the command name.
     */
    COMMAND_FAILED(ErrorKind.DATA, "command");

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
