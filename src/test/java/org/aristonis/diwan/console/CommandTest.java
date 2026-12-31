// --- about start ---
// desc: Tests that a command is data plus a body and that reading the data runs nothing.
// --- about end ---
package org.aristonis.diwan.console;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Arrays;
import java.util.concurrent.atomic.AtomicInteger;
import org.aristonis.diwan.console.input.Argument;
import org.aristonis.diwan.console.input.Option;
import org.aristonis.diwan.console.input.Values;
import org.aristonis.diwan.console.internal.run.CommandAccess;
import org.junit.jupiter.api.Test;

class CommandTest {

    @Test
    void readingTheDataGivesItBackAndDoesNotRunTheBody() {
        AtomicInteger runs = new AtomicInteger();
        Argument<String> table = Argument.required("table", Values.text());
        Option<Boolean> force = Option.flag("force");
        CommandSpec spec = CommandSpec.of("users:prune")
                .description("Remove old users")
                .help("Removes users who never signed in.")
                .example("users:prune accounts")
                .example("users:prune accounts --force")
                .alias("prune")
                .hidden()
                .input(table, force);
        Command command = Command.of(spec, run -> runs.incrementAndGet());

        CommandSpec read = command.spec();

        assertEquals("users:prune", read.name());
        assertEquals("Remove old users", read.description());
        assertEquals("Removes users who never signed in.", read.help());
        assertEquals(Arrays.asList("users:prune accounts", "users:prune accounts --force"),
                read.examples());
        assertEquals(Arrays.asList("prune"), read.aliases());
        assertTrue(read.isHidden());
        assertEquals(Arrays.asList(table, force), read.inputs());
        assertEquals(0, runs.get());
    }

    @Test
    void theHiddenAccessGivesTheBodyTheCommandWasMadeWith() {
        CommandBody body = run -> 0;

        Command command = Command.of(CommandSpec.of("migrate"), body);

        assertSame(body, CommandAccess.bodyOf(command));
    }

    @Test
    void aNullSpecOrBodyIsRefused() {
        CommandSpec spec = CommandSpec.of("migrate");

        assertThrows(NullPointerException.class, () -> Command.of(null, run -> 0));
        assertThrows(NullPointerException.class, () -> Command.of(spec, null));
    }

    @Test
    void toStringGivesTheKindAndTheNameOnly() {
        CommandSpec spec = CommandSpec.of("migrate")
                .description("zqxsecret")
                .help("zqxsecret")
                .example("zqxsecret")
                .input(Option.value("key", Values.text(), "zqxsecret"));
        Command command = Command.of(spec, run -> 0);

        String text = command.toString();

        assertEquals("command migrate", text);
        assertFalse(text.contains("zqxsecret"));
    }
}
