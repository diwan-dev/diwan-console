// --- about start ---
// desc: Tests which writers and level a run context gives to its run and to a called command.
// outline: RunContextTest, contextAt
// --- about end ---
package org.aristonis.diwan.console.internal.run;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.io.PrintWriter;
import java.io.StringWriter;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import org.aristonis.diwan.console.Verbosity;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

class RunContextTest {

    private final PrintWriter output = new PrintWriter(new StringWriter());
    private final PrintWriter errors = new PrintWriter(new StringWriter());
    private final List<Object> received = new ArrayList<>();
    private final RunContext.Caller caller = (command, arguments, out, err, level) -> {
        received.addAll(Arrays.asList(command, arguments, out, err, level));
        return 7;
    };

    @ParameterizedTest
    @EnumSource(mode = EnumSource.Mode.EXCLUDE, names = "QUIET")
    void aRunThatIsNotQuietWritesToTheWritersOfTheCaller(Verbosity level) {
        RunContext context = contextAt(level);

        assertSame(output, context.output());
        assertSame(errors, context.errors());
        assertEquals(level, context.level());
    }

    @Test
    void eachQuietContextHasItsOwnDiscardingOutput() {
        RunContext first = contextAt(Verbosity.QUIET);
        RunContext second = contextAt(Verbosity.QUIET);

        assertNotSame(output, first.output());
        assertSame(first.output(), first.output());
        assertNotSame(first.output(), second.output());
        assertSame(errors, first.errors());
    }

    @Test
    void aQuietCallGetsTheTrueWritersAndTheQuietLevel() {
        List<String> words = Arrays.asList("a", "b");

        int status = contextAt(Verbosity.QUIET).call("cache:clear", words, false);

        assertEquals(7, status);
        assertEquals("cache:clear", received.get(0));
        assertSame(words, received.get(1));
        assertSame(output, received.get(2));
        assertSame(errors, received.get(3));
        assertEquals(Verbosity.QUIET, received.get(4));
    }

    @Test
    void aSilentCallGetsTwoDiscardingWritersAndTheSameLevel() {
        int status = contextAt(Verbosity.DEBUG).call("cache:clear", Arrays.asList("a"), true);

        assertEquals(7, status);
        assertNotSame(output, received.get(2));
        assertNotSame(errors, received.get(3));
        assertNotSame(received.get(2), received.get(3));
        for (Object writer : received.subList(2, 4)) {
            // A closed PrintWriter shows its error only after a write.
            ((PrintWriter) writer).println("dropped");
            assertFalse(((PrintWriter) writer).checkError());
        }
        assertEquals(Verbosity.DEBUG, received.get(4));
    }

    @Test
    void aNullPartIsRefused() {
        Class<NullPointerException> refused = NullPointerException.class;
        Verbosity level = Verbosity.NORMAL;

        assertThrows(refused, () -> new RunContext(null, errors, level, caller));
        assertThrows(refused, () -> new RunContext(output, null, level, caller));
        assertThrows(refused, () -> new RunContext(output, errors, null, caller));
        assertThrows(refused, () -> new RunContext(output, errors, level, null));
    }

    private RunContext contextAt(Verbosity level) {
        return new RunContext(output, errors, level, caller);
    }
}
