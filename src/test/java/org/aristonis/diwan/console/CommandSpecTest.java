// --- about start ---
// desc: Tests the data of a command: names, aliases, copies, read-only lists and input checks.
// outline: CommandSpecTest, assertRefused
// --- about end ---
package org.aristonis.diwan.console;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Arrays;
import java.util.Collections;
import org.aristonis.diwan.console.exception.BadDefinitionReason;
import org.aristonis.diwan.console.exception.DiwanConsoleBadDefinitionException;
import org.aristonis.diwan.console.input.Argument;
import org.aristonis.diwan.console.input.Input;
import org.aristonis.diwan.console.input.Option;
import org.aristonis.diwan.console.input.Values;
import org.aristonis.diwan.console.internal.ListChecks;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.function.Executable;

class CommandSpecTest {

    private static void assertRefused(
            BadDefinitionReason reason, String name, Executable definition) {
        DiwanConsoleBadDefinitionException error =
                assertThrows(DiwanConsoleBadDefinitionException.class, definition);

        assertEquals(reason, error.reason());
        assertEquals(name, error.name());
    }

    @Test
    void aNewSpecHasEmptyTextsAndEmptyLists() {
        CommandSpec spec = CommandSpec.of("migrate");

        assertEquals("", spec.description());
        assertEquals("", spec.help());
        assertEquals(Collections.emptyList(), spec.examples());
        assertEquals(Collections.emptyList(), spec.aliases());
        assertEquals(Collections.emptyList(), spec.inputs());
        assertFalse(spec.isHidden());
    }

    @Test
    void everyMethodLeavesTheEarlierSpecAsItWas() {
        CommandSpec first = CommandSpec.of("migrate");

        first.description("d");
        first.help("h");
        first.example("e");
        first.alias("m");
        first.hidden();
        first.input(Option.flag("force"));

        assertEquals("", first.description());
        assertEquals("", first.help());
        assertEquals(Collections.emptyList(), first.examples());
        assertEquals(Collections.emptyList(), first.aliases());
        assertEquals(Collections.emptyList(), first.inputs());
        assertFalse(first.isHidden());
    }

    @Test
    void namesOfTheAcceptedFormDefineACommand() {
        for (String name : Arrays.asList("users:prune", "org.acme:install", "migrate",
                "kit.10")) {
            assertEquals(name, CommandSpec.of(name).name());
        }
    }

    @Test
    void aBadNameOrAliasIsRefused() {
        CommandSpec spec = CommandSpec.of("migrate");

        for (String bad : Arrays.asList("a::b", "a:", ":a", "a b", "a\n", "a\r", "")) {
            assertRefused(BadDefinitionReason.BAD_NAME, bad, () -> CommandSpec.of(bad));
            assertRefused(BadDefinitionReason.BAD_NAME, bad, () -> spec.alias(bad));
        }
    }

    @Test
    void anAliasThatDiffersOnlyInCaseIsAccepted() {
        CommandSpec spec = CommandSpec.of("migrate").alias("Migrate");

        assertEquals(Arrays.asList("Migrate"), spec.aliases());
    }

    @Test
    void anAliasEqualToTheNameIsRefused() {
        CommandSpec spec = CommandSpec.of(new String("migrate"));

        assertRefused(BadDefinitionReason.DUPLICATE_ALIAS, "migrate",
                () -> spec.alias(new String("migrate")));
    }

    @Test
    void anAliasEqualToAnEarlierOneIsRefused() {
        CommandSpec spec = CommandSpec.of("migrate").alias(new String("db:up"));

        assertRefused(BadDefinitionReason.DUPLICATE_ALIAS, "db:up",
                () -> spec.alias(new String("db:up")));
    }

    @Test
    void examplesAliasesAndInputsKeepTheOrderTheyWereAddedIn() {
        Argument<String> source = Argument.required("source", Values.text());
        Argument<String> target = Argument.required("target", Values.text());

        CommandSpec spec = CommandSpec.of("copy")
                .example("second")
                .example("first")
                .alias("cp")
                .alias("clone")
                .input(source)
                .input(target);

        assertEquals(Arrays.asList("second", "first"), spec.examples());
        assertEquals(Arrays.asList("cp", "clone"), spec.aliases());
        assertEquals(Arrays.asList(source, target), spec.inputs());
    }

    @Test
    void aChangeToTheHandedArrayIsNotSeen() {
        Argument<String> source = Argument.required("source", Values.text());
        Input<?>[] handed = {source};
        CommandSpec spec = CommandSpec.of("copy").input(handed);

        handed[0] = Option.flag("force");

        assertEquals(Arrays.asList(source), spec.inputs());
    }

    @Test
    void returnedListsRefuseEveryChange() {
        Argument<String> source = Argument.required("source", Values.text());
        CommandSpec spec = CommandSpec.of("copy").example("e").alias("cp").input(source);

        assertEquals(Arrays.asList("e"), spec.examples());
        assertEquals(Arrays.asList("cp"), spec.aliases());
        assertEquals(Arrays.asList(source), spec.inputs());
        ListChecks.assertRefusesEveryChange(spec.examples(), "x");
        ListChecks.assertRefusesEveryChange(spec.aliases(), "x");
        ListChecks.assertRefusesEveryChange(spec.inputs(), source);
    }

    @Test
    void emptyReturnedListsRefuseEveryChange() {
        CommandSpec spec = CommandSpec.of("copy");
        assertEquals(Collections.emptyList(), spec.examples());
        assertEquals(Collections.emptyList(), spec.aliases());
        assertEquals(Collections.emptyList(), spec.inputs());
        assertEquals(Collections.emptyList(), spec.input().inputs());

        ListChecks.assertRefusesEveryChange(spec.examples(), "x");
        ListChecks.assertRefusesEveryChange(spec.aliases(), "x");
        ListChecks.assertRefusesEveryChange(spec.inputs(), Option.flag("force"));
        ListChecks.assertRefusesEveryChange(spec.input().inputs(), Option.flag("force"));
    }

    @Test
    void anArgumentAndAnOptionMayNotShareAName() {
        CommandSpec spec = CommandSpec.of("show")
                .input(Argument.required(new String("id"), Values.text()));

        assertRefused(BadDefinitionReason.DUPLICATE_INPUT, "id",
                () -> spec.input(Option.flag(new String("id"))));
    }

    @Test
    void twoCopiesOfOneInputAreRefused() {
        Argument<String> id = Argument.required("id", Values.text());

        assertRefused(BadDefinitionReason.DUPLICATE_INPUT, "id",
                () -> CommandSpec.of("show").input(id, id.description("d")));
    }

    @Test
    void twoOptionsWithOneShortNameAreRefused() {
        Option<Boolean> force = Option.flag("force").shortName('f');
        Option<Boolean> fresh = Option.flag("fresh").shortName('f');

        assertRefused(BadDefinitionReason.DUPLICATE_SHORT_NAME, "f",
                () -> CommandSpec.of("migrate").input(force, fresh));
    }

    @Test
    void anArgumentAfterAListArgumentIsRefused() {
        CommandSpec spec = CommandSpec.of("drop")
                .input(Argument.list("tables", Values.text()));

        assertRefused(BadDefinitionReason.LIST_NOT_LAST, "tables",
                () -> spec.input(Argument.optional("schema", Values.text())));
    }

    @Test
    void aRequiredArgumentAfterAnOptionalOneIsRefused() {
        CommandSpec spec = CommandSpec.of("show")
                .input(Argument.optional("schema", Values.text()));

        assertRefused(BadDefinitionReason.REQUIRED_AFTER_OPTIONAL, "table",
                () -> spec.input(Argument.required("table", Values.text())));
    }

    @Test
    void theFirstProblemInDeclaredOrderIsReported() {
        assertRefused(BadDefinitionReason.REQUIRED_AFTER_OPTIONAL, "table",
                () -> CommandSpec.of("show").input(
                        Argument.optional("schema", Values.text()),
                        Argument.required("table", Values.text()),
                        Option.flag("schema")));
    }

    @Test
    void optionsMayStandAroundArguments() {
        CommandSpec spec = CommandSpec.of("drop").input(
                Option.flag("force"),
                Argument.required("schema", Values.text()),
                Argument.list("tables", Values.text()),
                Option.flag("pretend"));

        assertEquals(4, spec.inputs().size());
    }

    @Test
    void nullArgumentsAreRefused() {
        CommandSpec spec = CommandSpec.of("migrate");

        assertThrows(NullPointerException.class, () -> CommandSpec.of(null));
        assertThrows(NullPointerException.class, () -> spec.description(null));
        assertThrows(NullPointerException.class, () -> spec.help(null));
        assertThrows(NullPointerException.class, () -> spec.example(null));
        assertThrows(NullPointerException.class, () -> spec.alias(null));
        assertThrows(NullPointerException.class, () -> spec.input((Input<?>[]) null));
        assertThrows(NullPointerException.class, () -> spec.input((Input<?>) null));
    }

    @Test
    void toStringGivesTheKindAndTheNameOnly() {
        CommandSpec spec = CommandSpec.of("migrate")
                .description("zqxsecret")
                .input(Option.value("key", Values.text(), "zqxsecret"));

        String text = spec.toString();

        assertEquals("command spec migrate", text);
        assertTrue(spec.description().contains("zqxsecret"));
        assertFalse(text.contains("zqxsecret"));
    }
}
