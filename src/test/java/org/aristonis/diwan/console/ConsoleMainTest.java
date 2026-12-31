// --- about start ---
// desc: Tests the run behind the one line in main, in process: the order of its steps, the words
//   it hands on, the failure that passes and what it refuses.
// outline: ConsoleMainTest, kernel, run
// --- about end ---
package org.aristonis.diwan.console;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.io.BufferedWriter;
import java.io.PrintWriter;
import java.io.StringWriter;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import org.aristonis.diwan.console.terminal.Terminal;
import org.junit.jupiter.api.Test;

class ConsoleMainTest {

    private final List<String> events = new ArrayList<>();

    private CommandKernel kernel(CommandBody body, EndStep end) {
        return CommandKernel.builder("shop", "1")
                .add(Command.of(CommandSpec.of("go"), body))
                .atBootstrap(() -> events.add("start"))
                .atTerminate(end)
                .build();
    }

    private EndStep recordedEnd() {
        return (words, status) -> events.add("end " + words + " " + status);
    }

    private static int run(CommandKernel kernel, List<String> words) {
        return ConsoleMain.run(kernel, words, new CommandKernelTerminalTest.FakeTerminal(false));
    }

    @Test
    void theEndStepsRunAfterTheCommandAndGetItsStatus() {
        CommandKernel kernel = kernel(run -> {
            events.add("command");
            return 7;
        }, recordedEnd());

        int status = run(kernel, List.of("go"));

        assertEquals(7, status);
        assertEquals(List.of("start", "command", "end [go] 7"), events);
    }

    @Test
    void aFailedCommandGivesStatusOneToTheEndSteps() {
        CommandKernel kernel = kernel(run -> {
            throw new IllegalStateException("broken");
        }, recordedEnd());

        assertEquals(1, run(kernel, List.of("go")));
        assertEquals(List.of("start", "end [go] 1"), events);
    }

    @Test
    void theWordsAreCopiedBeforeTheCommandRuns() {
        List<String> words = new ArrayList<>(List.of("go"));
        CommandKernel kernel = kernel(run -> {
            words.set(0, "changed");
            return 0;
        }, recordedEnd());

        run(kernel, words);

        assertEquals(List.of("start", "end [go] 0"), events);
    }

    @Test
    void anErrorOfTheCommandPassesAfterTheEndStepsGotStatusOne() {
        Error failure = new Error("command");
        CommandKernel kernel = kernel(run -> {
            throw failure;
        }, recordedEnd());

        Error passed = assertThrows(Error.class, () -> run(kernel, List.of("go")));

        assertSame(failure, passed);
        assertEquals(List.of("start", "end [go] 1"), events);
    }

    @Test
    void anErrorOfAnEndStepAlonePasses() {
        Error failure = new Error("end");
        CommandKernel kernel = kernel(run -> 0, (words, status) -> {
            throw failure;
        });

        assertSame(failure, assertThrows(Error.class, () -> run(kernel, List.of("go"))));
    }

    @Test
    void anErrorOfAnEndStepIsDroppedWhileAnotherPasses() {
        Error first = new Error("command");
        CommandKernel kernel = kernel(run -> {
            throw first;
        }, (words, status) -> {
            events.add("end");
            throw new Error("end");
        });

        Error passed = assertThrows(Error.class, () -> run(kernel, List.of("go")));

        assertSame(first, passed);
        assertEquals(0, passed.getSuppressed().length);
        assertEquals(List.of("start", "end"), events);
    }

    @Test
    void theSameErrorObjectThrownAgainByAnEndStepStillArrives() {
        Error failure = new Error("both");
        CommandKernel kernel = kernel(run -> {
            throw failure;
        }, (words, status) -> {
            throw failure;
        });

        Error passed = assertThrows(Error.class, () -> run(kernel, List.of("go")));

        assertSame(failure, passed);
        assertEquals(0, passed.getSuppressed().length);
    }

    @Test
    void aSecondRunInTheSameJvmStartsCleanAfterAnError() {
        boolean[] isBroken = {true};
        CommandKernel kernel = kernel(run -> {
            if (isBroken[0]) {
                throw new Error("once");
            }
            return 3;
        }, recordedEnd());
        assertThrows(Error.class, () -> run(kernel, List.of("go")));
        isBroken[0] = false;
        events.clear();

        assertEquals(3, run(kernel, List.of("go")));
        assertEquals(List.of("end [go] 3"), events);
    }

    @Test
    void aNullKernelWordListWordOrTerminalIsRefusedBeforeAnythingRuns() {
        CommandKernel kernel = kernel(run -> 0, recordedEnd());
        CommandKernelTerminalTest.FakeTerminal terminal =
                new CommandKernelTerminalTest.FakeTerminal(false);
        List<String> words = List.of("go");

        assertThrows(NullPointerException.class, () -> ConsoleMain.run(null, words, terminal));
        assertThrows(NullPointerException.class, () -> ConsoleMain.run(kernel, null, terminal));
        assertThrows(NullPointerException.class,
                () -> ConsoleMain.run(kernel, Arrays.asList("go", null), terminal));
        assertThrows(NullPointerException.class, () -> ConsoleMain.run(kernel, words, null));
        assertEquals(List.of(), events);
    }

    @Test
    void theTextOfAnEndStepIsFlushedToTheTerminal() {
        StringWriter output = new StringWriter();
        StringWriter errors = new StringWriter();
        PrintWriter outputWriter = new PrintWriter(new BufferedWriter(output));
        PrintWriter errorWriter = new PrintWriter(new BufferedWriter(errors));
        Terminal terminal = new CommandKernelTerminalTest.FakeTerminal(false) {
            @Override
            public PrintWriter output() {
                return outputWriter;
            }

            @Override
            public PrintWriter errors() {
                return errorWriter;
            }
        };
        CommandKernel kernel = kernel(run -> 0, (words, status) -> {
            outputWriter.print("done");
            errorWriter.print("warned");
        });

        assertEquals(0, ConsoleMain.run(kernel, List.of("go"), terminal));
        assertEquals("done", output.toString());
        assertEquals("warned", errors.toString());
    }

    @Test
    void aTerminalThatFailsBeforeTheRunStartsRunsNoStep() {
        IllegalStateException failure = new IllegalStateException("no writer");
        Terminal terminal = new CommandKernelTerminalTest.FakeTerminal(false) {
            @Override
            public PrintWriter output() {
                throw failure;
            }
        };
        CommandKernel kernel = kernel(run -> 0, recordedEnd());

        assertSame(failure, assertThrows(IllegalStateException.class,
                () -> ConsoleMain.run(kernel, List.of("go"), terminal)));
        assertEquals(List.of(), events);
    }

    // Only refused calls: one that is accepted would end the JVM of the tests.
    @Test
    void theEntryRefusesNullBeforeItEndsTheProcess() {
        CommandKernel kernel = kernel(run -> 0, recordedEnd());
        String[] words = {"go"};

        assertThrows(NullPointerException.class, () -> ConsoleMain.exit(null, words));
        assertThrows(NullPointerException.class, () -> ConsoleMain.exit(kernel, null));
        assertThrows(NullPointerException.class,
                () -> ConsoleMain.exit(kernel, new String[] {"go", null}));
        assertThrows(NullPointerException.class, () -> ConsoleMain.exit(kernel, words, null));
        assertEquals(List.of(), events);
    }
}
