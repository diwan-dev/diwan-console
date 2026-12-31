// --- about start ---
// desc: The commands of one kernel by name and alias, with the names that two commands claim.
// outline: CommandRegistry, of, find, findArgument, names, commands, clientCommandCount,
//   isBuiltIn, contested, shownName, requireFreeGroup, lookUp, isContested
// --- about end ---
package org.aristonis.diwan.console.internal.kernel;

import java.util.ArrayList;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import org.aristonis.diwan.console.Command;
import org.aristonis.diwan.console.exception.BadDefinitionReason;
import org.aristonis.diwan.console.exception.DiwanConsoleBadDefinitionException;
import org.aristonis.diwan.console.exception.DiwanConsoleContestedCommandException;
import org.aristonis.diwan.console.exception.DiwanConsoleUnknownCommandException;
import org.aristonis.diwan.console.exception.UnknownCommandReason;
import org.aristonis.diwan.console.internal.text.Names;

/**
 * Finds a command by its exact name or alias, and refuses a name that two different commands
 * claim.
 *
 * <p>Commands are told apart by identity: one object given twice counts once. A contested name
 * is refused alone, so the other names of the same commands still work.
 *
 * <p>Thread safety: immutable and safe to share.
 */
public final class CommandRegistry {

    /** The name of the built-in command that reports the contested names. */
    public static final String CHECK_NAME = "console:check";

    private static final String NAME = "name";
    private static final String COMMAND = "command";
    private static final String DASH = "-";
    private static final String LIBRARY_GROUP = "console:";

    private final List<Command> commands;
    private final Map<Command, Set<String>> namesOfCommand;
    private final Map<String, List<Command>> claims;
    private final Map<String, List<Command>> contested;
    private final boolean pointToCheck;
    private final int clientCommandCount;

    private CommandRegistry(Map<Command, Set<String>> namesOfCommand, List<Command> commands,
            boolean hasBuiltIns, int clientCommandCount) {
        this.namesOfCommand = namesOfCommand;
        this.commands = Collections.unmodifiableList(commands);
        Map<String, List<Command>> byName = new LinkedHashMap<>();
        for (Command command : commands) {
            for (String name : namesOfCommand.get(command)) {
                byName.computeIfAbsent(name, key -> new ArrayList<>()).add(command);
            }
        }
        Map<String, List<Command>> clashes = new LinkedHashMap<>();
        byName.forEach((name, claimants) -> {
            if (claimants.size() > 1) {
                clashes.put(name, Collections.unmodifiableList(claimants));
            }
        });
        this.claims = byName;
        this.contested = Collections.unmodifiableMap(clashes);
        // Without the built-ins the check does not run, so a hint to it would mislead.
        this.pointToCheck = hasBuiltIns;
        this.clientCommandCount = clientCommandCount;
    }

    /**
     * Creates the registry of one kernel. Both arguments are copied.
     *
     * @param commands the commands of the client in registration order, named by their specs
     * @param builtInNames the built-in commands by each of their names, in their order; the
     *     names of their specs are not used; empty when the built-ins are off
     * @return the registry
     * @throws NullPointerException if an argument, a command or a name is {@code null}
     * @throws DiwanConsoleBadDefinitionException if a name or alias of a command of the client
     *     starts with {@code console:}
     */
    public static CommandRegistry of(List<Command> commands, Map<String, Command> builtInNames) {
        Objects.requireNonNull(commands, "commands");
        Objects.requireNonNull(builtInNames, "builtInNames");
        Map<Command, Set<String>> namesOfCommand = new IdentityHashMap<>();
        List<Command> inOrder = new ArrayList<>();
        builtInNames.forEach((name, command) -> {
            Objects.requireNonNull(name, NAME);
            Objects.requireNonNull(command, COMMAND);
            namesOfCommand.computeIfAbsent(command, key -> {
                inOrder.add(key);
                return new LinkedHashSet<>();
            }).add(name);
        });
        int builtInCount = inOrder.size();
        for (Command command : commands) {
            Objects.requireNonNull(command, COMMAND);
            requireFreeGroup(command);
            Set<String> names = namesOfCommand.computeIfAbsent(command, key -> {
                inOrder.add(key);
                return new LinkedHashSet<>();
            });
            names.add(command.spec().name());
            names.addAll(command.spec().aliases());
        }
        return new CommandRegistry(namesOfCommand, inOrder, !builtInNames.isEmpty(),
                inOrder.size() - builtInCount);
    }

    /**
     * Returns the command that has a name. The name is matched exactly, with no trimming and no
     * change of case. An error holds the name only when it has the form of a command name, so no
     * other typed text is written. An unknown name that starts with a dash is refused as a flag
     * that stands before the command name.
     *
     * @param name the asked name or alias
     * @return the command
     * @throws NullPointerException if {@code name} is {@code null}
     * @throws DiwanConsoleUnknownCommandException if no command has the name
     * @throws DiwanConsoleContestedCommandException if more than one command claims the name
     */
    public Command find(String name) {
        Objects.requireNonNull(name, NAME);
        UnknownCommandReason reason = name.startsWith(DASH)
                ? UnknownCommandReason.FLAG_BEFORE_COMMAND
                : UnknownCommandReason.NO_SUCH_COMMAND;
        return lookUp(name, Names.isCommandName(name) ? name : "", reason);
    }

    /**
     * Returns the command that a word after the command name asks for. It matches like
     * {@link #find(String)}, but an error never holds the word, because it is an argument.
     *
     * @param name the asked name or alias
     * @return the command
     * @throws NullPointerException if {@code name} is {@code null}
     * @throws DiwanConsoleUnknownCommandException if no command has the name
     * @throws DiwanConsoleContestedCommandException if more than one command claims the name
     */
    public Command findArgument(String name) {
        Objects.requireNonNull(name, NAME);
        return lookUp(name, "", UnknownCommandReason.NO_SUCH_COMMAND);
    }

    /**
     * Returns every name that runs a command, aliases included and contested names left out.
     *
     * @return a new unmodifiable list in {@code String.compareTo} order
     */
    public List<String> names() {
        List<String> names = new ArrayList<>(claims.keySet());
        names.removeAll(contested.keySet());
        Collections.sort(names);
        return Collections.unmodifiableList(names);
    }

    /**
     * Returns every command once: the built-ins in their order, then the commands of the client
     * in registration order. A command whose names are all contested is included.
     *
     * @return the commands, unmodifiable
     */
    public List<Command> commands() {
        return commands;
    }

    /**
     * Returns how many commands of the client are registered, one object counting once.
     *
     * @return the number of commands without the built-ins
     */
    public int clientCommandCount() {
        return clientCommandCount;
    }

    /**
     * Tells whether a command is one of the built-ins of this registry, by identity.
     *
     * @param command the command
     * @return {@code true} for a built-in command
     * @throws NullPointerException if {@code command} is {@code null}
     */
    boolean isBuiltIn(Command command) {
        Objects.requireNonNull(command, COMMAND);
        // The built-ins lead the list.
        return commands.subList(0, commands.size() - clientCommandCount).stream()
                .anyMatch(builtIn -> builtIn == command);
    }

    /**
     * Returns the names that two or more different commands claim.
     *
     * @return the claimants of each contested name, names and claimants in registration order,
     *     unmodifiable with its lists
     */
    public Map<String, List<Command>> contested() {
        return contested;
    }

    /**
     * Returns the name to show for a command: its main name, else its first alias that is not
     * contested. For a built-in it is its first name that is not contested and does not start
     * with a dash.
     *
     * @param command the command
     * @return the name, empty when no such name is left or the command is not registered
     * @throws NullPointerException if {@code command} is {@code null}
     */
    public Optional<String> shownName(Command command) {
        Objects.requireNonNull(command, COMMAND);
        return namesOfCommand.getOrDefault(command, Collections.<String>emptySet()).stream()
                .filter(name -> !name.startsWith(DASH) && !isContested(name))
                .findFirst();
    }

    private static void requireFreeGroup(Command command) {
        List<String> names = new ArrayList<>(command.spec().aliases());
        names.add(0, command.spec().name());
        for (String name : names) {
            if (name.startsWith(LIBRARY_GROUP)) {
                throw new DiwanConsoleBadDefinitionException(
                        name, BadDefinitionReason.RESERVED_NAME);
            }
        }
    }

    private Command lookUp(String name, String shown, UnknownCommandReason reason) {
        List<Command> claimants = claims.get(name);
        if (claimants == null) {
            throw new DiwanConsoleUnknownCommandException(shown, reason);
        }
        if (isContested(name)) {
            // A name that may not be written takes its claimants with it: they would tell it.
            List<String> mainNames = new ArrayList<>();
            if (!shown.isEmpty()) {
                for (Command claimant : claimants) {
                    mainNames.add(claimant.spec().name());
                }
            }
            throw new DiwanConsoleContestedCommandException(shown, mainNames, pointToCheck);
        }
        return claimants.get(0);
    }

    private boolean isContested(String name) {
        return contested.containsKey(name);
    }
}
