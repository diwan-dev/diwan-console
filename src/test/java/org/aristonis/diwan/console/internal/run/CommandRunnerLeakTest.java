// --- about start ---
// desc: Tests that no error or text form of a whole run shows a typed word or a default.
// outline: CommandRunnerLeakTest, Shade, refusalOfValue, refusal, assertHidden
// --- about end ---
package org.aristonis.diwan.console.internal.run;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.Arrays;
import java.util.List;
import org.aristonis.diwan.console.Command;
import org.aristonis.diwan.console.CommandSpec;
import org.aristonis.diwan.console.exception.DiwanConsoleWrongInputException;
import org.aristonis.diwan.console.exception.WrongInputReason;
import org.aristonis.diwan.console.input.Argument;
import org.aristonis.diwan.console.input.Option;
import org.aristonis.diwan.console.input.ValueType;
import org.aristonis.diwan.console.input.Values;
import org.aristonis.diwan.console.internal.LeakChecks;
import org.junit.jupiter.api.Test;

class CommandRunnerLeakTest {

    private static final String SECRET = "zqxsecret";

    private enum Shade {
        DARK_BLUE,
        LIGHT_PINK
    }

    @Test
    void aClientTypeFailureIsDropped() {
        ValueType<String> type = Values.of("token", text -> {
            IllegalStateException failure = new IllegalStateException(
                    "bad " + text, new IllegalArgumentException("cause " + text));
            failure.addSuppressed(new UnsupportedOperationException("suppressed " + text));
            throw failure;
        });

        DiwanConsoleWrongInputException error = refusalOfValue(type);

        assertEquals("java.lang.IllegalStateException", error.causeType());
        assertHidden(error);
    }

    @Test
    void aBadWholeNumberIsNotShown() {
        assertHidden(refusalOfValue(Values.integer()));
    }

    @Test
    void aBadDecimalIsNotShown() {
        assertHidden(refusalOfValue(Values.decimal()));
    }

    @Test
    void aBadEnumWordIsNotShown() {
        assertHidden(refusalOfValue(Values.choice(Shade.DARK_BLUE, Shade.LIGHT_PINK)));
    }

    @Test
    void textFormsHoldNoDefaultAndNoTypedWord() throws Exception {
        Argument<String> word = Argument.required("word", Values.text());
        Option<String> key = Option.value("key", Values.text(), "zqxdefault");
        CommandSpec withDefault = CommandSpec.of("report").input(word, key);
        Command command = Command.of(withDefault, run -> {
            assertEquals(SECRET, run.get(word));
            assertFalse(run.toString().contains(SECRET), "run");
            assertFalse(run.toString().contains("zqxdefault"), "run");
            return 0;
        });

        assertEquals(0, CommandRunner.run(command, Arrays.asList(SECRET)));
        assertFalse(key.toString().contains("zqxdefault"), "input");
        assertFalse(withDefault.toString().contains("zqxdefault"), "spec");
        assertFalse(command.toString().contains("zqxdefault"), "command");
    }

    @Test
    void errorsHoldNoDefault() {
        CommandSpec withDefaults = CommandSpec.of("report").input(
                Argument.required("word", Values.text()),
                Option.value("key", Values.text(), "zqxdefault"),
                Option.value("limit", Values.integer(), 987654));

        DiwanConsoleWrongInputException missing = refusal(withDefaults);
        DiwanConsoleWrongInputException badValue = refusal(withDefaults, "a", "--limit=abc");
        DiwanConsoleWrongInputException repeated =
                refusal(withDefaults, "a", "--key=b", "--key=c");

        assertEquals(WrongInputReason.MISSING, missing.reason());
        assertEquals(Arrays.asList("word"), missing.inputs());
        assertEquals(0, missing.position());
        assertEquals(WrongInputReason.BAD_VALUE, badValue.reason());
        assertEquals(Arrays.asList("limit"), badValue.inputs());
        assertEquals(2, badValue.position());
        assertEquals(WrongInputReason.REPEATED, repeated.reason());
        assertEquals(Arrays.asList("key"), repeated.inputs());
        assertEquals(3, repeated.position());
        LeakChecks.assertHoldsNowhere(missing, "zqxdefault", "987654");
        LeakChecks.assertHoldsNowhere(badValue, "zqxdefault", "987654");
        LeakChecks.assertHoldsNowhere(repeated, "zqxdefault", "987654");
    }

    private static DiwanConsoleWrongInputException refusalOfValue(ValueType<?> type) {
        CommandSpec one = CommandSpec.of("report").input(Argument.required("id", type));
        DiwanConsoleWrongInputException error = refusal(one, SECRET);

        assertEquals(WrongInputReason.BAD_VALUE, error.reason());
        assertEquals(Arrays.asList("id"), error.inputs());
        assertEquals(1, error.position());
        return error;
    }

    private static DiwanConsoleWrongInputException refusal(CommandSpec of, String... words) {
        Command command = Command.of(of, run -> 0);
        List<String> typed = Arrays.asList(words);
        return assertThrows(
                DiwanConsoleWrongInputException.class,
                () -> CommandRunner.run(command, typed));
    }

    private static void assertHidden(DiwanConsoleWrongInputException error) {
        assertFalse(error.getMessage().isEmpty());
        assertNull(error.getCause());
        assertEquals(0, error.getSuppressed().length);
        LeakChecks.assertHoldsNowhere(error, SECRET);
    }
}
