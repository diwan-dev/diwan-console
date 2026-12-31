// --- about start ---
// desc: Tests whole runs at a terminal: colour, plain forms, quiet and silent runs, nesting, a
//   refused terminal and that nothing of it is closed.
// outline: CommandKernelTerminalTest, FakeTerminal, CountingWriter
// --- about end ---
package org.aristonis.diwan.console;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.io.Closeable;
import java.io.IOException;
import java.io.PrintWriter;
import java.io.StringWriter;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Deque;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import org.aristonis.diwan.console.terminal.Reply;
import org.aristonis.diwan.console.terminal.Terminal;
import org.junit.jupiter.api.Test;

class CommandKernelTerminalTest {

    private static final String EOL = System.lineSeparator();
    private static final String ESC = "\u001B[";
    private static final String RESET = ESC + "0m";
    private static final String PLAIN_OUTPUT = "i" + EOL + "c" + EOL + "s" + EOL;
    private static final String PLAIN_ERRORS = "w" + EOL + "e" + EOL;
    private static final String COLOUR_ERRORS =
            ESC + "33mw" + RESET + EOL + ESC + "37;41me" + RESET + EOL;

    @Test
    void statusLinesHaveColourOnlyAtATerminalThatTakesIt() {
        CommandKernel kernel = CommandKernel.builder("shop", "1").add(paint()).build();
        FakeTerminal colour = new FakeTerminal(true);
        FakeTerminal plain = new FakeTerminal(false);

        assertEquals(0, kernel.handle(List.of("paint"), colour));
        assertEquals(0, kernel.handle(List.of("paint"), plain));

        assertEquals(ESC + "32mi" + RESET + EOL + ESC + "33mc" + RESET + EOL
                + ESC + "32;1ms" + RESET + EOL, colour.outputText());
        assertEquals(COLOUR_ERRORS, colour.errorText());
        assertEquals(PLAIN_OUTPUT, plain.outputText());
        assertEquals(PLAIN_ERRORS, plain.errorText());
    }

    @Test
    void theWriterFormAndACallFromCodeArePlain() {
        CommandKernel kernel = CommandKernel.builder("shop", "1").add(paint()).build();
        StringWriter output = new StringWriter();
        StringWriter errors = new StringWriter();

        assertEquals(0, kernel.handle(
                List.of("paint"), new PrintWriter(output), new PrintWriter(errors)));
        assertEquals(0, kernel.call(
                "paint", List.of(), new PrintWriter(output), new PrintWriter(errors)));

        assertEquals(PLAIN_OUTPUT + PLAIN_OUTPUT, output.toString());
        assertEquals(PLAIN_ERRORS + PLAIN_ERRORS, errors.toString());
    }

    @Test
    void aQuietRunAtAColourTerminalShowsOnlyWarnAndError() {
        CommandKernel kernel = CommandKernel.builder("shop", "1").add(paint()).build();
        FakeTerminal terminal = new FakeTerminal(true);

        assertEquals(0, kernel.handle(List.of("paint", "-q"), terminal));

        assertEquals("", terminal.outputText());
        assertEquals(COLOUR_ERRORS, terminal.errorText());
    }

    @Test
    void aSilentCallShowsNothingAndTakesTheDefault() {
        List<Object> received = new ArrayList<>();
        Command inner = Command.of(CommandSpec.of("inner"), run -> {
            received.add(run.ask().confirm("Go?", true));
            run.styled().table(List.of("name"), List.of(List.of("bob")));
            run.styled().error("broken");
            return 3;
        });
        Command outer = Command.of(CommandSpec.of("outer"), run -> {
            received.add(run.callSilently("inner"));
            return 0;
        });
        CommandKernel kernel = CommandKernel.builder("shop", "1").add(inner, outer).build();
        FakeTerminal terminal = new FakeTerminal(true, Reply.answer("no"));

        assertEquals(0, kernel.handle(List.of("outer"), terminal));

        assertEquals(List.of(true, 3), received);
        assertEquals(List.of(), terminal.prompts);
        assertEquals("", terminal.outputText());
        assertEquals("", terminal.errorText());
    }

    @Test
    void aCalledCommandKeepsColourAskingAndTheOuterQuietRun() {
        List<Object> received = new ArrayList<>();
        Command inner = Command.of(CommandSpec.of("inner"), run -> {
            run.styled().info("i");
            run.styled().warn("w");
            received.add(run.ask().confirm("Go?", false));
            return 0;
        });
        Command outer = Command.of(CommandSpec.of("outer"), run -> run.call("inner"));
        CommandKernel kernel = CommandKernel.builder("shop", "1").add(inner, outer).build();
        FakeTerminal terminal = new FakeTerminal(true, Reply.answer("yes"));
        FakeTerminal quiet = new FakeTerminal(true, Reply.answer("yes"));

        assertEquals(0, kernel.handle(List.of("outer"), terminal));
        assertEquals(0, kernel.handle(List.of("outer", "-q"), quiet));

        assertEquals(List.of(true, false), received);
        assertEquals(List.of("Go? (yes/no) [no]: "), terminal.prompts);
        assertEquals(ESC + "32mi" + RESET + EOL, terminal.outputText());
        assertEquals(ESC + "33mw" + RESET + EOL, terminal.errorText());
        assertEquals(List.of(), quiet.prompts);
        assertEquals("", quiet.outputText());
        assertEquals(ESC + "33mw" + RESET + EOL, quiet.errorText());
    }

    @Test
    void theKernelCalledFromACommandIsPlainUnlessItGetsATerminal() {
        AtomicReference<CommandKernel> built = new AtomicReference<>();
        List<Object> received = new ArrayList<>();
        FakeTerminal outerTerminal = new FakeTerminal(true);
        FakeTerminal innerTerminal = new FakeTerminal(true, Reply.answer("yes"));
        StringWriter written = new StringWriter();
        Command inner = Command.of(CommandSpec.of("inner"), run -> {
            run.styled().info("i");
            received.add(run.ask().confirm("Go?", false));
            return 0;
        });
        Command outer = Command.of(CommandSpec.of("outer"), run -> {
            PrintWriter writer = new PrintWriter(written);
            built.get().call("inner", List.of(), writer, writer);
            built.get().handle(List.of("inner"), writer, writer);
            built.get().handle(List.of("inner"), innerTerminal);
            return 0;
        });
        built.set(CommandKernel.builder("shop", "1").add(inner, outer).build());

        assertEquals(0, built.get().handle(List.of("outer"), outerTerminal));

        assertEquals(List.of(false, false, true), received);
        assertEquals("i" + EOL + "i" + EOL, written.toString());
        assertEquals(List.of(), outerTerminal.prompts);
        assertEquals(List.of("Go? (yes/no) [no]: "), innerTerminal.prompts);
        assertEquals(ESC + "32mi" + RESET + EOL, innerTerminal.outputText());
    }

    @Test
    void theTerminalAndItsWritersAreNeverClosed() {
        Command failing = Command.of(CommandSpec.of("boom"), run -> {
            throw new IllegalStateException();
        });
        CommandKernel kernel =
                CommandKernel.builder("shop", "1").add(paint(), failing).build();
        FakeTerminal terminal = new FakeTerminal(false);

        assertEquals(0, kernel.handle(List.of("paint"), terminal));
        assertEquals(1, kernel.handle(List.of("boom"), terminal));
        kernel.terminate(List.of("boom"), 1);

        assertEquals(0, terminal.closes);
        assertEquals(0, terminal.output.closes);
        assertEquals(0, terminal.errors.closes);
    }

    @Test
    void aMissingTerminalOrWriterIsRefusedBeforeTheStartSteps() {
        AtomicInteger starts = new AtomicInteger();
        CommandKernel kernel = CommandKernel.builder("shop", "1")
                .atBootstrap(starts::incrementAndGet)
                .build();
        Terminal noOutput = new FakeTerminal(false) {
            @Override
            public PrintWriter output() {
                return null;
            }
        };
        Terminal noErrors = new FakeTerminal(false) {
            @Override
            public PrintWriter errors() {
                return null;
            }
        };

        for (Terminal terminal : Arrays.asList(null, noOutput, noErrors)) {
            assertThrows(NullPointerException.class,
                    () -> kernel.handle(List.of("version"), terminal));
        }

        assertEquals(0, starts.get());
    }

    private static Command paint() {
        return Command.of(CommandSpec.of("paint"), run -> {
            run.styled().info("i");
            run.styled().comment("c");
            run.styled().success("s");
            run.styled().warn("w");
            run.styled().error("e");
            return 0;
        });
    }

    /** A terminal that can take colour, gives prepared replies and counts every close. */
    static class FakeTerminal implements Terminal, Closeable {

        final List<String> prompts = new ArrayList<>();
        final CountingWriter output = new CountingWriter();
        final CountingWriter errors = new CountingWriter();
        int closes;
        private final boolean colour;
        private final Deque<Reply<String>> replies;
        private final PrintWriter outputWriter = new PrintWriter(output);
        private final PrintWriter errorWriter = new PrintWriter(errors);

        // Its own constructor, so that no reply means no generic array.
        FakeTerminal(boolean colour) {
            this.colour = colour;
            this.replies = new ArrayDeque<>();
        }

        @SafeVarargs
        @SuppressWarnings("varargs")
        FakeTerminal(boolean colour, Reply<String>... replies) {
            this.colour = colour;
            this.replies = new ArrayDeque<>(Arrays.asList(replies));
        }

        @Override
        public PrintWriter output() {
            return outputWriter;
        }

        @Override
        public PrintWriter errors() {
            return errorWriter;
        }

        @Override
        public boolean isColorOutput() {
            return colour;
        }

        @Override
        public boolean isColorErrors() {
            return colour;
        }

        @Override
        public boolean isInteractive() {
            return true;
        }

        @Override
        public Reply<String> readLine(String prompt) {
            prompts.add(prompt);
            Reply<String> reply = replies.poll();
            return reply == null ? Reply.<String>end() : reply;
        }

        @Override
        public Reply<char[]> readHidden(String prompt) {
            prompts.add(prompt);
            return Reply.end();
        }

        @Override
        public void close() {
            closes++;
        }

        String outputText() {
            return output.toString();
        }

        String errorText() {
            return errors.toString();
        }
    }

    static final class CountingWriter extends StringWriter {

        int closes;

        @Override
        public void close() throws IOException {
            closes++;
        }
    }
}
