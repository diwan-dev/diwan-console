// --- about start ---
// desc: Tests what a command body sees of its run: values, words and the way to stop.
// outline: runOf, emptyRun
// --- about end ---
package org.aristonis.diwan.console;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicBoolean;
import org.aristonis.diwan.console.exception.BadDefinitionReason;
import org.aristonis.diwan.console.exception.DiwanConsoleBadDefinitionException;
import org.aristonis.diwan.console.exception.DiwanConsoleCommandFailedException;
import org.aristonis.diwan.console.input.Argument;
import org.aristonis.diwan.console.input.Input;
import org.aristonis.diwan.console.input.Values;
import org.aristonis.diwan.console.internal.run.CommandAccess;
import org.aristonis.diwan.console.internal.token.InputValues;
import org.junit.jupiter.api.Test;

class CommandRunTest {

    private static CommandRun runOf(List<String> tokens, Map<Input<?>, Object> values) {
        // Making a command installs the way to a new run.
        Command.of(CommandSpec.of("migrate"), run -> 0);
        return CommandAccess.newRun("migrate", tokens, new InputValues(values));
    }

    private static CommandRun emptyRun() {
        return runOf(Collections.<String>emptyList(), new HashMap<Input<?>, Object>());
    }

    @Test
    void getGivesTheValueOfTheInput() {
        Argument<Integer> days = Argument.required("days", Values.integer());
        Map<Input<?>, Object> values = new HashMap<>();
        values.put(days, 7);

        int value = runOf(Collections.<String>emptyList(), values).get(days);

        assertEquals(7, value);
    }

    @Test
    void getWithAnOlderCopyOfAnInputWorks() {
        Argument<Integer> days = Argument.required("days", Values.integer());
        Map<Input<?>, Object> values = new HashMap<>();
        values.put(days.description("How many days"), 7);

        int value = runOf(Collections.<String>emptyList(), values).get(days);

        assertEquals(7, value);
    }

    @Test
    void getWithAnInputTheCommandDoesNotHoldIsRefused() {
        Argument<Integer> held = Argument.required("days", Values.integer());
        Argument<Integer> other = Argument.required("days", Values.integer());
        Map<Input<?>, Object> values = new HashMap<>();
        values.put(held, 7);
        CommandRun run = runOf(Collections.<String>emptyList(), values);

        DiwanConsoleBadDefinitionException error =
                assertThrows(DiwanConsoleBadDefinitionException.class, () -> run.get(other));

        assertEquals(BadDefinitionReason.UNKNOWN_INPUT, error.reason());
        assertEquals("days", error.name());
    }

    @Test
    void tokensGivesTheListTheRunWasMadeWith() {
        List<String> tokens = Collections.unmodifiableList(Arrays.asList("\"x\"", "*.txt"));

        CommandRun run = runOf(tokens, new HashMap<Input<?>, Object>());

        assertSame(tokens, run.tokens());
    }

    @Test
    void failWithoutThrowStopsTheBody() {
        AtomicBoolean wentOn = new AtomicBoolean();
        CommandBody body = run -> {
            run.fail("x");
            wentOn.set(true);
            return 0;
        };
        CommandRun run = emptyRun();

        DiwanConsoleCommandFailedException error =
                assertThrows(DiwanConsoleCommandFailedException.class, () -> body.run(run));

        assertEquals("migrate", error.command());
        assertFalse(wentOn.get());
    }

    @Test
    void failKeepsTheTextAsGiven() {
        CommandRun run = emptyRun();

        DiwanConsoleCommandFailedException error = assertThrows(
                DiwanConsoleCommandFailedException.class, () -> run.fail("100% %s"));

        assertEquals("migrate", error.command());
        // The base class puts the code in front of the message, so only the end is compared.
        assertTrue(error.getMessage().endsWith("100% %s"), error.getMessage());
    }

    @Test
    void toStringGivesNoTypedWordAndNoValue() {
        Argument<String> key = Argument.value("key", Values.text(), "zqxsecret");
        Map<Input<?>, Object> values = new HashMap<>();
        values.put(key, "zqxsecret");
        CommandRun run = runOf(Collections.singletonList("zqxsecret"), values);

        String text = run.toString();

        assertEquals("zqxsecret", run.get(key));
        assertEquals("command run migrate", text);
        assertFalse(text.contains("zqxsecret"));
    }
}
