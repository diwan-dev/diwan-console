// --- about start ---
// desc: Tests how CommandRegistry finds commands, refuses contested names and lists what it holds.
// outline: CommandRegistryTest, command, builtIns, assertUnknown, assertContested, context
// --- about end ---
package org.aristonis.diwan.console.internal.kernel;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.aristonis.diwan.console.Command;
import org.aristonis.diwan.console.CommandSpec;
import org.aristonis.diwan.console.exception.BadDefinitionReason;
import org.aristonis.diwan.console.exception.DiwanConsoleBadDefinitionException;
import org.aristonis.diwan.console.exception.DiwanConsoleContestedCommandException;
import org.aristonis.diwan.console.exception.DiwanConsoleUnknownCommandException;
import org.aristonis.diwan.console.exception.UnknownCommandReason;
import org.aristonis.diwan.console.internal.ListChecks;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class CommandRegistryTest {

    private static final Map<String, Command> NO_BUILT_INS = Collections.emptyMap();

    private static final String PREFIX_UNKNOWN = "diwan.console.UNKNOWN_COMMAND: ";
    private static final String PREFIX_CONTESTED = "diwan.console.CONTESTED_COMMAND: ";

    private final Command list = command("list");
    private final Command help = command("help");
    private final Command version = command("version");
    private final Command check = command("console:check");

    private static Command command(String name, String... aliases) {
        CommandSpec spec = CommandSpec.of(name);
        for (String alias : aliases) {
            spec = spec.alias(alias);
        }
        return Command.of(spec, run -> 0);
    }

    private Map<String, Command> builtIns() {
        Map<String, Command> names = new LinkedHashMap<>();
        names.put("list", list);
        names.put("help", help);
        names.put("--help", help);
        names.put("-h", help);
        names.put("version", version);
        names.put("--version", version);
        names.put("-V", version);
        names.put("console:check", check);
        return names;
    }

    private static void assertUnknown(CommandRegistry registry, String asked, String shown) {
        DiwanConsoleUnknownCommandException error = assertThrows(
                DiwanConsoleUnknownCommandException.class, () -> registry.find(asked));

        UnknownCommandReason reason = asked.startsWith("-")
                ? UnknownCommandReason.FLAG_BEFORE_COMMAND
                : UnknownCommandReason.NO_SUCH_COMMAND;
        assertEquals(shown, error.command());
        assertEquals(reason, error.reason());
        assertEquals(context("command", shown, "reason", reason), error.context());
        String message = shown.isEmpty() ? "unknown command" : "unknown command " + shown;
        assertEquals(PREFIX_UNKNOWN + (asked.startsWith("-")
                ? "unknown command; flags stand after the command name" : message),
                error.getMessage());
        assertNull(error.getCause());
    }

    private static void assertContested(CommandRegistry registry, String asked, String message) {
        DiwanConsoleContestedCommandException error = assertThrows(
                DiwanConsoleContestedCommandException.class, () -> registry.find(asked));

        assertEquals(asked, error.command());
        assertEquals(PREFIX_CONTESTED + message, error.getMessage());
    }

    private static Map<String, Object> context(
            String firstKey, Object firstValue, String secondKey, Object secondValue) {
        Map<String, Object> map = new LinkedHashMap<>();
        map.put(firstKey, firstValue);
        map.put(secondKey, secondValue);
        return map;
    }

    @Test
    void aCommandIsFoundByItsNameAndByItsAlias() {
        Command prune = command("users:prune", "prune");
        CommandRegistry registry = CommandRegistry.of(Arrays.asList(prune), builtIns());

        assertSame(prune, registry.find("users:prune"));
        assertSame(prune, registry.find("prune"));
    }

    @Test
    void aNameBuiltAtRunTimeIsFoundLikeALiteral() {
        Command prune = command("users:prune", "prune");
        CommandRegistry registry = CommandRegistry.of(Arrays.asList(prune), builtIns());

        assertSame(prune, registry.find(new String("users:prune")));
        assertSame(prune, registry.find(new String("prune")));
        assertSame(help, registry.find(new String("--help")));
        assertSame(help, registry.find(new String("-h")));
        assertSame(version, registry.find(new String("--version")));
        assertSame(version, registry.find(new String("-V")));
    }

    @ParameterizedTest
    @ValueSource(strings = {"Users:prune", "users:PRUNE", "user", "users", "users:prun"})
    void anotherCaseOrAPrefixIsUnknown(String asked) {
        CommandRegistry registry = CommandRegistry.of(
                Arrays.asList(command("users:prune")), builtIns());

        assertUnknown(registry, asked, asked);
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "", " ", "users:prune ", " users:prune", "users:prune\n", "zqx secret", "c.*", "(",
        "cache|users", "x\u001b[31m", "--HELP", "--nope"})
    void aWordThatIsNotACommandNameIsUnknownAndNotWritten(String asked) {
        CommandRegistry registry = CommandRegistry.of(
                Arrays.asList(command("users:prune")), builtIns());

        assertUnknown(registry, asked, "");
    }

    @Test
    void aBuiltInHasOnlyTheNamesOfTheMap() {
        Command builtIn = command("own:name", "own-alias");
        CommandRegistry registry = CommandRegistry.of(
                new ArrayList<Command>(), Collections.singletonMap("list", builtIn));

        assertEquals(Arrays.asList("list"), registry.names());
        assertUnknown(registry, "own:name", "own:name");
        assertUnknown(registry, "own-alias", "own-alias");
    }

    @Test
    void twoCommandsWithOneNameRunUnderNeither() {
        CommandRegistry registry = CommandRegistry.of(
                Arrays.asList(command("db:seed"), command("db:seed")), builtIns());

        assertContested(registry, "db:seed",
                "more than one command claims the name db:seed: db:seed, db:seed;"
                        + " run console:check for details");
        assertEquals(2, registry.contested().get("db:seed").size());
    }

    @Test
    void aNameClaimedAsAnAliasIsRefusedAndTheOtherNamesRun() {
        Command seed = command("db:seed", "seed");
        Command load = command("data:load", "db:seed");
        CommandRegistry registry = CommandRegistry.of(Arrays.asList(seed, load), builtIns());

        assertContested(registry, "db:seed",
                "more than one command claims the name db:seed: db:seed, data:load;"
                        + " run console:check for details");
        assertSame(seed, registry.find("seed"));
        assertSame(load, registry.find("data:load"));
    }

    @Test
    void anAliasClaimedTwiceIsContested() {
        Command first = command("a", "x");
        Command second = command("b", "x");
        CommandRegistry registry = CommandRegistry.of(Arrays.asList(first, second), builtIns());

        assertEquals(Collections.singletonMap("x", Arrays.asList(first, second)),
                registry.contested());
    }

    @Test
    void aClientCommandNamedAsABuiltInContestsThatName() {
        Command clientList = command("list");
        CommandRegistry registry = CommandRegistry.of(Arrays.asList(clientList), builtIns());

        assertContested(registry, "list",
                "more than one command claims the name list: list, list;"
                        + " run console:check for details");
        assertEquals(Arrays.asList(list, clientList), registry.contested().get("list"));
    }

    @ParameterizedTest
    @ValueSource(strings = {"console:check", "console:mine"})
    void aClientNameOrAliasOfTheLibraryGroupIsRefused(String reserved) {
        for (Command command : Arrays.asList(command(reserved), command("a", reserved))) {
            for (Map<String, Command> builtIns : Arrays.asList(builtIns(), NO_BUILT_INS)) {
                DiwanConsoleBadDefinitionException error = assertThrows(
                        DiwanConsoleBadDefinitionException.class,
                        () -> CommandRegistry.of(Arrays.asList(command), builtIns));

                assertEquals(reserved, error.name());
                assertEquals(BadDefinitionReason.RESERVED_NAME, error.reason());
            }
        }
    }

    @Test
    void theClientCommandCountLeavesTheBuiltInsOutAndCountsOneObjectOnce() {
        Command seed = command("db:seed");

        CommandRegistry registry = CommandRegistry.of(
                Arrays.asList(seed, seed, command("list")), builtIns());

        assertEquals(2, registry.clientCommandCount());
    }

    @Test
    void theMessageHasNoHintWithoutTheBuiltIns() {
        CommandRegistry registry = CommandRegistry.of(
                Arrays.asList(command("a"), command("a")), NO_BUILT_INS);

        assertContested(registry, "a", "more than one command claims the name a: a, a");
    }

    @Test
    void theSameCommandObjectGivenTwiceCountsOnce() {
        Command seed = command("db:seed", "seed");
        CommandRegistry registry = CommandRegistry.of(Arrays.asList(seed, seed), NO_BUILT_INS);

        assertSame(seed, registry.find("db:seed"));
        assertSame(seed, registry.find("seed"));
        assertEquals(Arrays.asList(seed), registry.commands());
        assertEquals(Collections.emptyMap(), registry.contested());
    }

    @Test
    void twoCommandsThatLookAlikeAreTwo() {
        Command first = command("a");
        Command second = command("a");
        CommandRegistry registry = CommandRegistry.of(
                Arrays.asList(first, second), NO_BUILT_INS);

        assertNotSame(first, second);
        assertEquals(Arrays.asList(first, second), registry.commands());
        assertEquals(Arrays.asList(first, second), registry.contested().get("a"));
    }

    @Test
    void findArgumentNeverHoldsTheWord() {
        CommandRegistry registry = CommandRegistry.of(
                Arrays.asList(command("db:seed"), command("db:seed")), builtIns());

        DiwanConsoleUnknownCommandException unknown = assertThrows(
                DiwanConsoleUnknownCommandException.class,
                () -> registry.findArgument("zqx:secret"));
        DiwanConsoleContestedCommandException contested = assertThrows(
                DiwanConsoleContestedCommandException.class,
                () -> registry.findArgument("db:seed"));

        assertEquals(PREFIX_UNKNOWN + "unknown command", unknown.getMessage());
        assertEquals(context("command", "", "reason", UnknownCommandReason.NO_SUCH_COMMAND),
                unknown.context());
        assertEquals(PREFIX_CONTESTED + "more than one command claims that name;"
                + " run console:check for details", contested.getMessage());
        assertEquals(context("command", "", "claimants", Collections.emptyList()),
                contested.context());
        assertSame(list, registry.findArgument("list"));
    }

    @Test
    void theEmptyNameIsUnknown() {
        CommandRegistry registry = CommandRegistry.of(Arrays.asList(command("a")), builtIns());

        assertUnknown(registry, "", "");
        assertThrows(DiwanConsoleUnknownCommandException.class, () -> registry.findArgument(""));
    }

    @Test
    void namesAreInCompareToOrder() {
        CommandRegistry registry = CommandRegistry.of(
                Arrays.asList(command("zeta", "zz", "aa"), command("alpha"), command("a10"),
                        command("a2"), command("Zed"), command("b:x"), command("B:x")),
                builtIns());

        assertEquals(
                Arrays.asList("--help", "--version", "-V", "-h", "B:x", "Zed", "a10", "a2", "aa",
                        "alpha", "b:x", "console:check", "help", "list", "version", "zeta", "zz"),
                registry.names());
    }

    @Test
    void aContestedNameIsNotInTheNames() {
        CommandRegistry registry = CommandRegistry.of(
                Arrays.asList(command("a", "x"), command("b", "x")), NO_BUILT_INS);

        assertEquals(Arrays.asList("a", "b"), registry.names());
    }

    @Test
    void commandsAreTheBuiltInsInMapOrderThenTheClientCommands() {
        Command zeta = command("zeta");
        Command alpha = command("alpha");
        CommandRegistry registry = CommandRegistry.of(Arrays.asList(zeta, alpha), builtIns());

        assertEquals(Arrays.asList(list, help, version, check, zeta, alpha), registry.commands());
    }

    @Test
    void clashesAndTheirClaimantsKeepRegistrationOrder() {
        Command zeta = command("zeta");
        Command load = command("data:load", "zeta");
        Command alpha = command("alpha");
        Command beta = command("beta", "alpha");
        Command third = command("third", "zeta");
        Command clientList = command("list");
        CommandRegistry registry = CommandRegistry.of(
                Arrays.asList(zeta, load, alpha, beta, third, clientList), builtIns());

        Map<String, List<Command>> contested = registry.contested();

        assertEquals(Arrays.asList("list", "zeta", "alpha"),
                new ArrayList<>(contested.keySet()));
        assertEquals(Arrays.asList(list, clientList), contested.get("list"));
        assertEquals(Arrays.asList(zeta, load, third), contested.get("zeta"));
        assertEquals(Arrays.asList(alpha, beta), contested.get("alpha"));
    }

    @Test
    void theReturnedListsAndTheContestedMapAreReadOnly() {
        Command first = command("a");
        Command second = command("a");
        CommandRegistry registry = CommandRegistry.of(
                Arrays.asList(first, second, command("b")), builtIns());
        Map<String, List<Command>> contested = registry.contested();
        Class<UnsupportedOperationException> refused = UnsupportedOperationException.class;

        ListChecks.assertRefusesEveryChange(registry.names(), "b");
        ListChecks.assertRefusesEveryChange(registry.commands(), first);
        ListChecks.assertRefusesEveryChange(contested.get("a"), first);
        assertThrows(refused, () -> contested.put("b", new ArrayList<Command>()));
        assertThrows(refused, () -> contested.remove("a"));
        assertThrows(refused, contested::clear);
        assertThrows(refused, () -> contested.keySet().remove("a"));
        assertThrows(refused,
                () -> contested.entrySet().iterator().next().setValue(new ArrayList<Command>()));
        assertEquals(Arrays.asList(first, second), registry.contested().get("a"));
    }

    @Test
    void eachCallOfNamesGivesANewList() {
        CommandRegistry registry = CommandRegistry.of(Arrays.asList(command("a")), NO_BUILT_INS);

        assertNotSame(registry.names(), registry.names());
    }

    @Test
    void aLaterChangeOfTheGivenListAndMapChangesNothing() {
        Command first = command("a");
        List<Command> commands = new ArrayList<>(Arrays.asList(first));
        Map<String, Command> names = builtIns();
        CommandRegistry registry = CommandRegistry.of(commands, names);
        List<String> before = registry.names();

        commands.set(0, command("changed"));
        commands.add(command("added"));
        names.clear();

        assertSame(first, registry.find("a"));
        assertSame(list, registry.find("list"));
        assertEquals(before, registry.names());
        assertEquals(Arrays.asList(list, help, version, check, first), registry.commands());
    }

    @Test
    void theShownNameIsTheMainNameElseTheFirstFreeAliasInTheOrderAdded() {
        Command free = command("free", "f");
        Command taken = command("taken", "zz", "aa");
        Command rival = command("taken");
        CommandRegistry registry = CommandRegistry.of(
                Arrays.asList(free, taken, rival), NO_BUILT_INS);

        assertEquals(Optional.of("free"), registry.shownName(free));
        assertEquals(Optional.of("zz"), registry.shownName(taken));
        assertEquals(Optional.empty(), registry.shownName(rival));
    }

    @Test
    void theShownNameOfABuiltInIsItsFirstFreeNameWithoutADash() {
        Command dashFirst = command("x");
        Command dashOnly = command("y");
        Map<String, Command> names = new LinkedHashMap<>();
        names.put("--long", dashFirst);
        names.put("taken", dashFirst);
        names.put("plain", dashFirst);
        names.put("-o", dashOnly);
        CommandRegistry registry = CommandRegistry.of(Arrays.asList(command("taken")), names);

        assertEquals(Optional.of("plain"), registry.shownName(dashFirst));
        assertEquals(Optional.empty(), registry.shownName(dashOnly));
    }

    @Test
    void aCommandThatWasNotRegisteredHasNoShownName() {
        CommandRegistry registry = CommandRegistry.of(Arrays.asList(command("a")), NO_BUILT_INS);

        assertEquals(Optional.empty(), registry.shownName(command("a")));
    }

    @Test
    void nullInputIsRefused() {
        CommandRegistry registry = CommandRegistry.of(new ArrayList<Command>(), NO_BUILT_INS);
        List<Command> withNull = Arrays.asList((Command) null);
        Map<String, Command> nullName = Collections.singletonMap(null, list);
        Map<String, Command> nullCommand = Collections.singletonMap("list", null);
        List<Command> none = new ArrayList<>();

        assertThrows(NullPointerException.class, () -> CommandRegistry.of(null, NO_BUILT_INS));
        assertThrows(NullPointerException.class, () -> CommandRegistry.of(none, null));
        assertThrows(NullPointerException.class,
                () -> CommandRegistry.of(withNull, NO_BUILT_INS));
        assertThrows(NullPointerException.class, () -> CommandRegistry.of(none, nullName));
        assertThrows(NullPointerException.class, () -> CommandRegistry.of(none, nullCommand));
        assertThrows(NullPointerException.class, () -> registry.find(null));
        assertThrows(NullPointerException.class, () -> registry.findArgument(null));
        assertThrows(NullPointerException.class, () -> registry.shownName(null));
    }
}
