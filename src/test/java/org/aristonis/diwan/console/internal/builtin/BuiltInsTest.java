// --- about start ---
// desc: Tests the built-in commands and the two flag screens through a real registry and
//   dispatcher.
// outline: BuiltInsTest, builtIns, kernel, handle, call, printed, prune, pruneHelp, hidden,
//   contestedPair, listRow, lines
// --- about end ---
package org.aristonis.diwan.console.internal.builtin;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.PrintWriter;
import java.io.StringWriter;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Supplier;
import org.aristonis.diwan.console.Command;
import org.aristonis.diwan.console.CommandSpec;
import org.aristonis.diwan.console.exception.DiwanConsoleContestedCommandException;
import org.aristonis.diwan.console.exception.DiwanConsoleUnknownCommandException;
import org.aristonis.diwan.console.input.Argument;
import org.aristonis.diwan.console.input.Values;
import org.aristonis.diwan.console.internal.config.Settings;
import org.aristonis.diwan.console.internal.kernel.CommandDispatcher;
import org.aristonis.diwan.console.internal.kernel.CommandRegistry;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class BuiltInsTest {

    private static final String TITLE = "shop 2.4.0";

    private final StringWriter output = new StringWriter();
    private final StringWriter errors = new StringWriter();
    private final PrintWriter out = new PrintWriter(output);
    private final PrintWriter err = new PrintWriter(errors);
    private final AtomicInteger runs = new AtomicInteger();

    @Test
    void theNamesAreInTheirOrderAndTheDashFormsShareOneCommand() {
        Map<String, Command> names = builtIns().commandsByName();

        assertEquals(
                Arrays.asList("list", "help", "--help", "-h", "version", "--version", "-V",
                        "console:check"),
                new ArrayList<>(names.keySet()));
        assertSame(names.get("help"), names.get("--help"));
        assertSame(names.get("help"), names.get("-h"));
        assertSame(names.get("version"), names.get("--version"));
        assertSame(names.get("version"), names.get("-V"));
        assertNotSame(names.get("list"), names.get("help"));
    }

    @Test
    void theNamesCannotBeChangedAndKeepTheSameCommands() {
        BuiltIns builtIns = builtIns();
        Map<String, Command> names = builtIns.commandsByName();

        assertThrows(UnsupportedOperationException.class, () -> names.remove("list"));
        assertThrows(UnsupportedOperationException.class,
                () -> names.put("x", names.get("list")));
        assertSame(names.get("list"), builtIns.commandsByName().get("list"));
    }

    @Test
    void theRegistryIsNotAskedBeforeACommandRuns() {
        AtomicInteger asked = new AtomicInteger();
        Supplier<CommandRegistry> supplier = () -> {
            asked.incrementAndGet();
            return null;
        };

        new BuiltIns("shop", "2.4.0", supplier).commandsByName();

        assertEquals(0, asked.get());
    }

    @Test
    void nullArgumentsAreRefused() {
        Supplier<CommandRegistry> supplier = () -> null;

        assertThrows(NullPointerException.class, () -> new BuiltIns(null, "1", supplier));
        assertThrows(NullPointerException.class, () -> new BuiltIns("shop", null, supplier));
        assertThrows(NullPointerException.class, () -> new BuiltIns("shop", "1", null));
    }

    @ParameterizedTest
    @ValueSource(strings = {"version", "--version", "-V"})
    void theVersionCommandPrintsTheNameAndTheVersion(String word) {
        CommandDispatcher dispatcher = kernel();

        assertEquals(0, handle(dispatcher, word));
        assertEquals(lines(TITLE), output.toString());
    }

    @ParameterizedTest
    @ValueSource(strings = {"--version", "-V"})
    void aVersionFlagPrintsTheVersionInPlaceOfTheCommand(String flag) {
        CommandDispatcher dispatcher = kernel(prune());

        assertEquals(0, handle(dispatcher, "users:prune", flag));
        assertEquals(lines(TITLE), output.toString());
        assertEquals(0, runs.get());
    }

    @Test
    void theListShowsTheTitleAndEveryCommandThatIsNotHidden() {
        CommandDispatcher dispatcher = kernel(prune(), hidden());

        assertEquals(0, handle(dispatcher, "list"));
        assertEquals(
                lines(TITLE, "", "Commands:",
                        listRow("help", "Shows how to use a command"),
                        listRow("list", "Lists the commands"),
                        listRow("version", "Shows the name and version of the application"),
                        " console",
                        listRow("console:check", "Checks the commands for problems"),
                        " users",
                        listRow("users:prune", "[prune] Deletes users")),
                output.toString());
    }

    @Test
    void theListWithAGroupShowsThatBlockOnly() {
        CommandDispatcher dispatcher = kernel(prune());

        assertEquals(0, handle(dispatcher, "list", "users"));
        assertEquals(
                lines(TITLE, "", "Commands:", " users",
                        "  users:prune  [prune] Deletes users"),
                output.toString());
    }

    @Test
    void anEmptyGroupIsRefused() {
        CommandDispatcher dispatcher = kernel(prune());

        assertEquals(1, handle(dispatcher, "list", ""));
        assertEquals("", output.toString());
    }

    @Test
    void helpWithoutACommandShowsTheList() {
        CommandDispatcher dispatcher = kernel(prune());
        String list = printed(dispatcher, "list");

        assertEquals(list, printed(dispatcher, "help"));
        assertEquals(list, printed(dispatcher, "--help"));
        assertEquals(list, printed(dispatcher, "-h"));
    }

    @Test
    void helpShowsTheCommandNamedByItsNameOrAlias() {
        CommandDispatcher dispatcher = kernel(prune());
        String help = pruneHelp();

        assertEquals(help, printed(dispatcher, "help", "users:prune"));
        assertEquals(help, printed(dispatcher, "help", "prune"));
        assertEquals(help, printed(dispatcher, "--help", "users:prune"));
        assertEquals(help, printed(dispatcher, "-h", "users:prune"));
        assertEquals(0, runs.get());
    }

    @ParameterizedTest
    @ValueSource(strings = {"--help", "-h"})
    void aHelpFlagShowsTheHelpInPlaceOfACommandThatMissesAnArgument(String flag) {
        CommandDispatcher dispatcher = kernel(prune());

        assertEquals(0, handle(dispatcher, "users:prune", flag));
        assertEquals(pruneHelp(), output.toString());
        assertEquals("", errors.toString());
        assertEquals(0, runs.get());
    }

    @Test
    void helpShowsAHiddenCommand() {
        CommandDispatcher dispatcher = kernel(hidden());

        assertEquals(
                lines("Description:", "  Drops the cache", "", "Usage:", "  cache:drop"),
                printed(dispatcher, "help", "cache:drop"));
    }

    @Test
    void helpExplainsItself() {
        CommandDispatcher dispatcher = kernel();

        assertEquals(
                lines("Description:", "  Shows how to use a command", "",
                        "Usage:", "  help [<command>]", "",
                        "Arguments:", "  command  The command to explain", "",
                        "Examples:", "  help list"),
                printed(dispatcher, "help", "--help"));
    }

    @Test
    void helpOfAnEmptyNameIsRefusedAndIsNotTheList() {
        CommandDispatcher dispatcher = kernel();

        assertEquals(1, handle(dispatcher, "help", ""));
        assertEquals("", output.toString());
        assertTrue(errors.toString().contains("unknown command"), errors.toString());
    }

    @ParameterizedTest
    @ValueSource(strings = {"help", "list"})
    void anUnknownNameTypedAsAnArgumentIsNotWritten(String command) {
        CommandDispatcher dispatcher = kernel();

        assertEquals(1, handle(dispatcher, command, "zqx:secret"));
        String sentence = command.equals("help")
                ? "unknown command" : "no command group with that name";
        assertTrue(errors.toString().contains(sentence), errors.toString());
        assertFalse(errors.toString().contains("zqx"), errors.toString());

        DiwanConsoleUnknownCommandException refused = assertThrows(
                DiwanConsoleUnknownCommandException.class,
                () -> call(dispatcher, command, "zqx:secret"));
        assertEquals("", refused.command());
        assertFalse(refused.getMessage().contains("zqx"), refused.getMessage());
        assertFalse(refused.context().toString().contains("zqx"));
    }

    @Test
    void aContestedNameTypedAsTheArgumentOfHelpIsNotWritten() {
        CommandDispatcher dispatcher = kernel(contestedPair());

        assertEquals(1, handle(dispatcher, "help", "db:seed"));
        assertFalse(errors.toString().isEmpty());
        assertFalse(errors.toString().contains("db:seed"), errors.toString());

        DiwanConsoleContestedCommandException refused = assertThrows(
                DiwanConsoleContestedCommandException.class,
                () -> call(dispatcher, "help", "db:seed"));
        assertEquals("", refused.command());
        assertFalse(refused.getMessage().contains("db:seed"), refused.getMessage());
        assertFalse(refused.context().toString().contains("db:seed"));
    }

    @Test
    void aContestedNameTypedAsTheArgumentOfListIsNotWritten() {
        CommandDispatcher dispatcher = kernel(contestedPair());

        assertEquals(1, handle(dispatcher, "list", "db:seed"));
        assertFalse(errors.toString().isEmpty());
        assertFalse(errors.toString().contains("db:seed"), errors.toString());

        DiwanConsoleUnknownCommandException refused = assertThrows(
                DiwanConsoleUnknownCommandException.class,
                () -> call(dispatcher, "list", "db:seed"));
        assertEquals("", refused.command());
        assertFalse(refused.getMessage().contains("db:seed"), refused.getMessage());
        assertFalse(refused.context().toString().contains("db:seed"));
    }

    @Test
    void aTypedEscapeCharacterDoesNotReachTheErrorLine() {
        CommandDispatcher dispatcher = kernel();

        assertEquals(1, handle(dispatcher, "x\u001b[31m"));
        assertFalse(errors.toString().isEmpty());
        assertEquals(-1, errors.toString().indexOf('\u001b'));
    }

    @Test
    void aQuietListWritesNothing() {
        CommandDispatcher dispatcher = kernel();

        assertTrue(printed(dispatcher, "list").contains("console:check"));
        assertEquals("", printed(dispatcher, "list", "-q"));
    }

    @Test
    void theCheckFindsNothingInTheBuiltIns() {
        CommandDispatcher dispatcher = kernel();

        assertEquals(0, handle(dispatcher, "console:check"));
        assertEquals(lines("No problems in 0 commands."), output.toString());
    }

    @Test
    void theCheckGivesTheStatusOfWhatItFinds() {
        CommandDispatcher dispatcher = kernel(contestedPair());

        assertEquals(1, handle(dispatcher, "console:check"));
        assertTrue(output.toString().contains("db:seed"), output.toString());
    }

    private BuiltIns builtIns() {
        return new BuiltIns("shop", "2.4.0", () -> null);
    }

    private CommandDispatcher kernel(Command... commands) {
        CommandRegistry[] made = new CommandRegistry[1];
        BuiltIns builtIns = new BuiltIns("shop", "2.4.0", () -> made[0]);
        made[0] = CommandRegistry.of(Arrays.asList(commands), builtIns.commandsByName());
        return new CommandDispatcher(made[0], CommandDispatcher.LIST_NAME, builtIns,
                Collections.emptyList(), Collections.emptyList(), Collections.emptyList(), null,
                Settings.defaults());
    }

    private int handle(CommandDispatcher dispatcher, String... words) {
        return dispatcher.handle(Arrays.asList(words), out, err);
    }

    private int call(CommandDispatcher dispatcher, String command, String word) {
        return dispatcher.call(command, Collections.singletonList(word), out, err);
    }

    // The result text of one successful run alone.
    private String printed(CommandDispatcher dispatcher, String... words) {
        output.getBuffer().setLength(0);
        assertEquals(0, handle(dispatcher, words));
        return output.toString();
    }

    private Command prune() {
        CommandSpec spec = CommandSpec.of("users:prune")
                .alias("prune")
                .description("Deletes users")
                .input(Argument.required("id", Values.text()).description("The user"));
        return Command.of(spec, run -> runs.incrementAndGet());
    }

    private static String pruneHelp() {
        return lines("Description:", "  Deletes users", "",
                "Usage:", "  users:prune <id>", "",
                "Arguments:", "  id  The user", "",
                "Aliases:", "  prune");
    }

    private Command hidden() {
        CommandSpec spec = CommandSpec.of("cache:drop").description("Drops the cache").hidden();
        return Command.of(spec, run -> runs.incrementAndGet());
    }

    private Command[] contestedPair() {
        return new Command[] {
            Command.of(CommandSpec.of("db:seed"), run -> runs.incrementAndGet()),
            Command.of(CommandSpec.of("data:load").alias("db:seed"),
                    run -> runs.incrementAndGet())
        };
    }

    // The name column is as wide as "console:check", the longest name in these tests.
    private static String listRow(String name, String text) {
        StringBuilder row = new StringBuilder("  ").append(name);
        while (row.length() < "  console:check".length()) {
            row.append(' ');
        }
        return row.append("  ").append(text).toString();
    }

    private static String lines(String... lines) {
        StringBuilder text = new StringBuilder();
        for (String line : lines) {
            text.append(line).append(System.lineSeparator());
        }
        return text.toString();
    }
}
