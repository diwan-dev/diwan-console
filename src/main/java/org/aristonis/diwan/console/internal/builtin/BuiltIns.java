// --- about start ---
// desc: The commands the package brings (list, help, version, check) and the two flag screens.
// outline: BuiltIns, commandsByName, help, version, listCommand, helpCommand, versionCommand,
//   checkCommand
// --- about end ---
package org.aristonis.diwan.console.internal.builtin;

import java.io.PrintWriter;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.function.Supplier;
import org.aristonis.diwan.console.Command;
import org.aristonis.diwan.console.CommandSpec;
import org.aristonis.diwan.console.input.Argument;
import org.aristonis.diwan.console.input.Values;
import org.aristonis.diwan.console.internal.kernel.CommandDispatcher;
import org.aristonis.diwan.console.internal.kernel.CommandRegistry;
import org.aristonis.diwan.console.internal.kernel.Screens;
import org.aristonis.diwan.console.internal.token.RunFlags;

/**
 * The built-in commands of one kernel, and the texts that the help and version flags print.
 *
 * <p>The registry holds these commands and these commands read the registry, so it is asked for
 * only when a command runs.
 *
 * <p>Thread safety: immutable and safe to share, when the supplier is.
 */
public final class BuiltIns implements Screens {

    private static final String HELP_NAME = "help";
    private static final String VERSION_NAME = "version";
    private static final int SUCCESS_STATUS = 0;

    private final String title;
    private final Supplier<CommandRegistry> registry;
    private final Map<String, Command> commandsByName;

    /**
     * Creates the built-in commands of one kernel.
     *
     * @param name the name of the application
     * @param version the version of the application
     * @param registry the source of the commands of the kernel, these ones included
     * @throws NullPointerException if an argument is {@code null}
     */
    public BuiltIns(String name, String version, Supplier<CommandRegistry> registry) {
        Objects.requireNonNull(name, "name");
        Objects.requireNonNull(version, "version");
        this.title = name + " " + version;
        this.registry = Objects.requireNonNull(registry, "registry");

        Map<String, Command> names = new LinkedHashMap<>();
        names.put(CommandDispatcher.LIST_NAME, listCommand());
        Command help = helpCommand();
        names.put(HELP_NAME, help);
        RunFlags.HELP_WORDS.forEach(word -> names.put(word, help));
        Command versionCommand = versionCommand();
        names.put(VERSION_NAME, versionCommand);
        RunFlags.VERSION_WORDS.forEach(word -> names.put(word, versionCommand));
        names.put(CommandRegistry.CHECK_NAME, checkCommand());
        this.commandsByName = Collections.unmodifiableMap(names);
    }

    /**
     * Returns the built-in commands by each name that runs them.
     *
     * @return the commands in their registration order, unmodifiable
     */
    public Map<String, Command> commandsByName() {
        return commandsByName;
    }

    /**
     * Prints the help of one command.
     *
     * @param command the command to describe
     * @param output the writer for the result; neither flushed nor closed here
     * @throws NullPointerException if an argument is {@code null}
     */
    @Override
    public void help(Command command, PrintWriter output) {
        HelpScreen.print(command.spec(), output);
    }

    /**
     * Prints the name and version of the application on one line.
     *
     * @param output the writer for the result; neither flushed nor closed here
     * @throws NullPointerException if {@code output} is {@code null}
     */
    @Override
    public void version(PrintWriter output) {
        output.println(title);
    }

    private Command listCommand() {
        Argument<Optional<String>> group = Argument.optional("group", Values.text())
                .description("The only block of commands to show");
        CommandSpec spec = CommandSpec.of(CommandDispatcher.LIST_NAME)
                .description("Lists the commands")
                .example("list console")
                .input(group);
        return Command.of(spec, run -> {
            ListScreen.print(registry.get(), title, run.get(group), run.output());
            return SUCCESS_STATUS;
        });
    }

    private Command helpCommand() {
        Argument<Optional<String>> command = Argument.optional("command", Values.text())
                .description("The command to explain");
        CommandSpec spec = CommandSpec.of(HELP_NAME)
                .description("Shows how to use a command")
                .example("help list")
                .input(command);
        return Command.of(spec, run -> {
            Optional<String> asked = run.get(command);
            if (asked.isPresent()) {
                help(registry.get().findArgument(asked.get()), run.output());
            } else {
                ListScreen.print(registry.get(), title, Optional.empty(), run.output());
            }
            return SUCCESS_STATUS;
        });
    }

    private Command versionCommand() {
        CommandSpec spec = CommandSpec.of(VERSION_NAME)
                .description("Shows the name and version of the application")
                .example("version");
        return Command.of(spec, run -> {
            version(run.output());
            return SUCCESS_STATUS;
        });
    }

    private Command checkCommand() {
        CommandSpec spec = CommandSpec.of(CommandRegistry.CHECK_NAME)
                .description("Checks the commands for problems")
                .example(CommandRegistry.CHECK_NAME);
        return Command.of(spec, run -> CommandCheck.print(registry.get(), run.output()));
    }
}
