// --- about start ---
// desc: Tests the exact text of the list of commands: order, blocks, other names and refusals.
// outline: ListScreenTest, command, registry, screen, lines
// --- about end ---
package org.aristonis.diwan.console.internal.builtin;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.io.PrintWriter;
import java.io.StringWriter;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import org.aristonis.diwan.console.Command;
import org.aristonis.diwan.console.CommandSpec;
import org.aristonis.diwan.console.exception.DiwanConsoleUnknownCommandException;
import org.aristonis.diwan.console.exception.UnknownCommandReason;
import org.aristonis.diwan.console.internal.kernel.CommandRegistry;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.parallel.ResourceLock;
import org.junit.jupiter.api.parallel.Resources;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class ListScreenTest {

    private static Command command(String name, String description, String... aliases) {
        CommandSpec spec = CommandSpec.of(name).description(description);
        for (String alias : aliases) {
            spec = spec.alias(alias);
        }
        return Command.of(spec, run -> {
            throw new AssertionError("list runs no command");
        });
    }

    private static CommandRegistry registry(Command... commands) {
        return CommandRegistry.of(Arrays.asList(commands), Collections.emptyMap());
    }

    private static CommandRegistry shop() {
        Command secret = Command.of(
                CommandSpec.of("secret:dump").description("Not shown").hidden(), run -> 0);
        return registry(
                command("users:prune", "Delete old users", "prune"),
                command("cache:clear", "Clear the cache"),
                secret,
                command("up", "Start the application"));
    }

    private static String screen(CommandRegistry registry, Optional<String> block) {
        StringWriter text = new StringWriter();
        ListScreen.print(registry, "shop 2.4.0", block, new PrintWriter(text));
        return text.toString();
    }

    private static String lines(String... lines) {
        StringBuilder text = new StringBuilder();
        for (String line : lines) {
            text.append(line).append(System.lineSeparator());
        }
        return text.toString();
    }

    private static String shopScreen() {
        return lines(
                "shop 2.4.0",
                "",
                "Commands:",
                "  up           Start the application",
                " cache",
                "  cache:clear  Clear the cache",
                " users",
                "  users:prune  [prune] Delete old users");
    }

    @Test
    void namesWithoutAColonStandBeforeTheBlocksAndAHiddenCommandIsLeftOut() {
        assertEquals(shopScreen(), screen(shop(), Optional.empty()));
    }

    @ParameterizedTest
    @ValueSource(strings = {"tr-TR", "ar-EG"})
    @ResourceLock(Resources.LOCALE)
    void theScreenIsTheSameUnderAnotherDefaultLocale(String tag) {
        Locale before = Locale.getDefault();
        try {
            Locale.setDefault(Locale.forLanguageTag(tag));

            assertEquals(shopScreen(), screen(shop(), Optional.empty()));
        } finally {
            Locale.setDefault(before);
        }
    }

    @Test
    void commandsAndBlocksStandInTheOrderOfThePlainText() {
        CommandRegistry registry = registry(
                command("zeta", "", "zz", "aa"),
                command("alpha", ""),
                command("a10", ""),
                command("a2", ""),
                command("Zed", ""),
                command("b:x", ""),
                command("B:x", ""));

        assertEquals(lines(
                "shop 2.4.0",
                "",
                "Commands:",
                "  Zed",
                "  a10",
                "  a2",
                "  alpha",
                "  zeta   [zz|aa]",
                " B",
                "  B:x",
                " b",
                "  b:x"), screen(registry, Optional.empty()));
    }

    @Test
    void theColumnFollowsTheLongestShownNameAndNotAHiddenOne() {
        Command hidden = Command.of(
                CommandSpec.of("a-very-long-hidden-name").hidden(), run -> 0);

        assertEquals(lines("shop 2.4.0", "", "Commands:", "  up  Start"),
                screen(registry(hidden, command("up", "Start")), Optional.empty()));
    }

    @Test
    void aLineBreakInADescriptionBecomesOneSpaceAndNoLineEndsInSpaces() {
        CommandRegistry registry = registry(
                command("one", "first\r\nsecond\nthird\rfourth\u2028fifth"),
                command("two", "ends here \n"));

        assertEquals(lines(
                "shop 2.4.0",
                "",
                "Commands:",
                "  one  first second third fourth fifth",
                "  two  ends here"), screen(registry, Optional.empty()));
    }

    @Test
    void aContestedMainNameGivesWayToTheFirstFreeAlias() {
        CommandRegistry registry = registry(
                command("db:seed", "Seed", "seed", "db:fill", "fill"),
                command("db:seed", "Other", "seed"));

        assertEquals(lines(
                "shop 2.4.0",
                "",
                "Commands:",
                " db",
                "  db:fill  [fill] Seed"), screen(registry, Optional.empty()));
    }

    @Test
    void theDashNamesOfABuiltInAreNotShown() {
        Command help = command("help", "Show help");
        Map<String, Command> builtIns = new LinkedHashMap<>();
        builtIns.put("help", help);
        builtIns.put("--help", help);
        builtIns.put("-h", help);
        CommandRegistry registry = CommandRegistry.of(Collections.emptyList(), builtIns);

        assertEquals(lines("shop 2.4.0", "", "Commands:", "  help  Show help"),
                screen(registry, Optional.empty()));
    }

    @Test
    void withABlockOnlyThatBlockIsWritten() {
        assertEquals(lines(
                "shop 2.4.0",
                "",
                "Commands:",
                " users",
                "  users:prune  [prune] Delete old users"),
                screen(shop(), Optional.of("users")));
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "up", "secret", "Cache", "c.che", "c.*", "(", "cache|users"})
    void anUnknownBlockIsRefusedWithoutTheWordBeforeAnythingIsWritten(String block) {
        StringWriter text = new StringWriter();

        DiwanConsoleUnknownCommandException error = assertThrows(
                DiwanConsoleUnknownCommandException.class,
                () -> ListScreen.print(
                        shop(), "shop 2.4.0", Optional.of(block), new PrintWriter(text)));

        assertEquals("", error.command());
        assertEquals(UnknownCommandReason.NO_SUCH_GROUP, error.reason());
        assertEquals("", text.toString());
    }

    @Test
    void withNoCommandToShowTheListSaysSo() {
        Command hidden = Command.of(CommandSpec.of("up").hidden(), run -> 0);

        assertEquals(lines("shop 2.4.0", "", "No commands."),
                screen(registry(hidden), Optional.empty()));
    }
}
