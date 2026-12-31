// --- about start ---
// desc: The data of a command, immutable, with the checks over its names and inputs.
// outline: CommandSpec, of, description, help, example, alias, hidden, input, name, examples,
//   aliases, isHidden, inputs, toString, requireCommandName, appended, checkInputs
// --- about end ---
package org.aristonis.diwan.console;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import org.aristonis.diwan.console.exception.BadDefinitionReason;
import org.aristonis.diwan.console.exception.DiwanConsoleBadDefinitionException;
import org.aristonis.diwan.console.input.Argument;
import org.aristonis.diwan.console.input.Input;
import org.aristonis.diwan.console.input.Option;
import org.aristonis.diwan.console.internal.text.Names;

/**
 * The data of a command: its name, texts, aliases, hidden mark and inputs.
 *
 * <p>Every method that changes something returns a new spec and leaves this one as it was. A
 * text that was never given is the empty text. Every returned list is unmodifiable.
 *
 * <p>Thread safety: immutable and safe to share.
 */
public final class CommandSpec {

    private final String name;
    private final String description;
    private final String help;
    private final List<String> examples;
    private final List<String> aliases;
    private final boolean hidden;
    private final List<Input<?>> inputs;

    private CommandSpec(String name, String description, String help, List<String> examples,
            List<String> aliases, boolean hidden, List<Input<?>> inputs) {
        this.name = name;
        this.description = description;
        this.help = help;
        this.examples = examples;
        this.aliases = aliases;
        this.hidden = hidden;
        this.inputs = inputs;
    }

    /**
     * Creates the data of a command that has a name and nothing else.
     *
     * <p>A name is ASCII letters and digits in parts joined by one dot, dash or underscore,
     * with at most one colon that splits a group from an action. Case counts.
     *
     * @param name the name of the command
     * @return the new spec
     * @throws NullPointerException if {@code name} is {@code null}
     * @throws DiwanConsoleBadDefinitionException if the name does not have that form
     */
    public static CommandSpec of(String name) {
        requireCommandName(name);
        return new CommandSpec(name, "", "",
                Collections.unmodifiableList(new ArrayList<String>()),
                Collections.unmodifiableList(new ArrayList<String>()),
                false,
                Collections.unmodifiableList(new ArrayList<Input<?>>()));
    }

    /**
     * Returns a spec with a short description, in place of an earlier one.
     *
     * @param description the short description
     * @return the new spec
     * @throws NullPointerException if {@code description} is {@code null}
     */
    public CommandSpec description(String description) {
        Objects.requireNonNull(description, "description");
        return new CommandSpec(name, description, help, examples, aliases, hidden, inputs);
    }

    /**
     * Returns a spec with a help text, in place of an earlier one.
     *
     * @param help the long help text
     * @return the new spec
     * @throws NullPointerException if {@code help} is {@code null}
     */
    public CommandSpec help(String help) {
        Objects.requireNonNull(help, "help");
        return new CommandSpec(name, description, help, examples, aliases, hidden, inputs);
    }

    /**
     * Returns a spec with one more usage example after the earlier ones.
     *
     * @param example the usage example
     * @return the new spec
     * @throws NullPointerException if {@code example} is {@code null}
     */
    public CommandSpec example(String example) {
        Objects.requireNonNull(example, "example");
        return new CommandSpec(name, description, help, appended(examples, example), aliases,
                hidden, inputs);
    }

    /**
     * Returns a spec with one more alias after the earlier ones.
     *
     * <p>An alias has the form of a command name. Case counts, so {@code Migrate} is a valid
     * alias of {@code migrate}.
     *
     * @param alias the other name of the command
     * @return the new spec
     * @throws NullPointerException if {@code alias} is {@code null}
     * @throws DiwanConsoleBadDefinitionException if the alias does not have the form of a
     *     name, or equals the name or an earlier alias
     */
    public CommandSpec alias(String alias) {
        requireCommandName(alias);
        if (alias.equals(name) || aliases.contains(alias)) {
            throw new DiwanConsoleBadDefinitionException(
                    alias, BadDefinitionReason.DUPLICATE_ALIAS);
        }
        return new CommandSpec(name, description, help, examples, appended(aliases, alias),
                hidden, inputs);
    }

    /**
     * Returns a spec that carries the hidden mark.
     *
     * @return the new spec
     */
    public CommandSpec hidden() {
        return new CommandSpec(name, description, help, examples, aliases, true, inputs);
    }

    /**
     * Returns a spec with more inputs after the earlier ones.
     *
     * <p>The array is copied. The whole list is checked in declared order, and the first
     * problem is the one reported: two inputs with one name, two options with one short name,
     * an argument after a list argument, or a required argument after an argument that is not
     * required. Options may stand anywhere.
     *
     * @param inputs the arguments and options to add, in order
     * @return the new spec
     * @throws NullPointerException if {@code inputs} or one of them is {@code null}
     * @throws DiwanConsoleBadDefinitionException if the list of inputs is wrong
     */
    public CommandSpec input(Input<?>... inputs) {
        Objects.requireNonNull(inputs, "inputs");
        List<Input<?>> all = new ArrayList<>(this.inputs);
        for (Input<?> input : inputs.clone()) {
            all.add(Objects.requireNonNull(input, "input"));
        }
        checkInputs(all);
        return new CommandSpec(name, description, help, examples, aliases, hidden,
                Collections.unmodifiableList(all));
    }

    /**
     * Returns the name of the command.
     *
     * @return the name
     */
    public String name() {
        return name;
    }

    /**
     * Returns the short description.
     *
     * @return the description, empty when none was given
     */
    public String description() {
        return description;
    }

    /**
     * Returns the help text.
     *
     * @return the help text, empty when none was given
     */
    public String help() {
        return help;
    }

    /**
     * Returns the usage examples.
     *
     * @return the examples in the order added, unmodifiable
     */
    public List<String> examples() {
        return examples;
    }

    /**
     * Returns the other names of the command.
     *
     * @return the aliases in the order added, unmodifiable
     */
    public List<String> aliases() {
        return aliases;
    }

    /**
     * Tells whether the command carries the hidden mark.
     *
     * @return {@code true} when the command is hidden
     */
    public boolean isHidden() {
        return hidden;
    }

    /**
     * Returns the inputs of the command.
     *
     * @return the arguments and options in the order added, unmodifiable
     */
    public List<Input<?>> inputs() {
        return inputs;
    }

    /**
     * Returns the kind and the command name, without any text or default of the command.
     *
     * @return the short description of this spec
     */
    @Override
    public String toString() {
        return "command spec " + name;
    }

    private static void requireCommandName(String name) {
        if (!Names.isCommandName(name)) {
            throw new DiwanConsoleBadDefinitionException(name, BadDefinitionReason.BAD_NAME);
        }
    }

    private static List<String> appended(List<String> list, String text) {
        List<String> copy = new ArrayList<>(list);
        copy.add(text);
        return Collections.unmodifiableList(copy);
    }

    private static void checkInputs(List<Input<?>> all) {
        Set<String> names = new HashSet<>();
        Set<Character> shortNames = new HashSet<>();
        String listArgument = null;
        boolean hasOptionalArgument = false;
        for (Input<?> input : all) {
            if (!names.add(input.name())) {
                throw new DiwanConsoleBadDefinitionException(
                        input.name(), BadDefinitionReason.DUPLICATE_INPUT);
            }
            if (input instanceof Option) {
                Character shortName = ((Option<?>) input).shortName().orElse(null);
                if (shortName != null && !shortNames.add(shortName)) {
                    throw new DiwanConsoleBadDefinitionException(
                            shortName.toString(), BadDefinitionReason.DUPLICATE_SHORT_NAME);
                }
            }
            if (input instanceof Argument) {
                if (listArgument != null) {
                    throw new DiwanConsoleBadDefinitionException(
                            listArgument, BadDefinitionReason.LIST_NOT_LAST);
                }
                if (input.isRequired() && hasOptionalArgument) {
                    throw new DiwanConsoleBadDefinitionException(
                            input.name(), BadDefinitionReason.REQUIRED_AFTER_OPTIONAL);
                }
                listArgument = input.isList() ? input.name() : null;
                hasOptionalArgument |= !input.isRequired();
            }
        }
    }
}
