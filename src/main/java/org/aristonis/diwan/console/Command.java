// --- about start ---
// desc: A command: its data (CommandSpec) plus the code to run (CommandBody).
// outline: Command (of, spec, body, toString)
// --- about end ---
package org.aristonis.diwan.console;

import java.util.Objects;
import org.aristonis.diwan.console.internal.run.CommandAccess;

/**
 * A command: the data that describes it and the code that runs it.
 *
 * <p>The data is read through {@link #spec()} and reading it never runs the code.
 *
 * <p>Thread safety: immutable. One command serves many runs and threads at once, so its
 * {@link CommandBody} must not keep the state of a run in fields.
 */
public final class Command {

    // A run is only ever made for an existing command, so both functions are set before any use.
    static {
        CommandAccess.install(Command::body, CommandRun::new);
    }

    private final CommandSpec spec;
    private final CommandBody body;

    private Command(CommandSpec spec, CommandBody body) {
        this.spec = spec;
        this.body = body;
    }

    /**
     * Creates a command from its data and its code.
     *
     * @param spec the data of the command
     * @param body the code to run
     * @return the new command
     * @throws NullPointerException if an argument is {@code null}
     */
    public static Command of(CommandSpec spec, CommandBody body) {
        Objects.requireNonNull(spec, "spec");
        Objects.requireNonNull(body, "body");
        return new Command(spec, body);
    }

    /**
     * Returns the data of the command.
     *
     * @return the name, texts, aliases, hidden mark and inputs
     */
    public CommandSpec spec() {
        return spec;
    }

    // Not public: a caller of the body would skip the status and error rules of a run.
    CommandBody body() {
        return body;
    }

    /**
     * Returns the kind and the command name, without any text or default of the command.
     *
     * @return the short description of this command
     */
    @Override
    public String toString() {
        return "command " + spec.name();
    }
}
