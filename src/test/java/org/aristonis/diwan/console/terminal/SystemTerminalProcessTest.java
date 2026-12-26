// --- about start ---
// desc: Tests the process terminal in a second JVM with piped streams: no terminal, no colour
//   unless forced, no answer from a pipe, the two streams and a reader that is gone.
// outline: SystemTerminalProcessTest, Child, main
// --- about end ---
package org.aristonis.diwan.console.terminal;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.io.IOException;
import java.io.PrintWriter;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import org.aristonis.diwan.console.ChildJvm;
import org.junit.jupiter.api.Test;

class SystemTerminalProcessTest {

    private static List<String> linesOf(String text) {
        return text.lines().collect(Collectors.toList());
    }

    private static List<String> stateWith(Map<String, String> environment)
            throws IOException, InterruptedException {
        try (ChildJvm child = ChildJvm.start(
                Child.class, List.of(), List.of("state"), environment)) {
            child.write("yes\n");
            assertEquals(0, child.awaitExit(), child.errorText());
            return linesOf(child.output());
        }
    }

    private static List<String> state(boolean isColored) {
        return List.of(
                "interactive=false",
                "colorOutput=" + isColored,
                "colorErrors=" + isColored,
                "line=Reply[end]",
                "hidden=Reply[end]");
    }

    @Test
    void theSystemTerminalIsOneObject() {
        assertSame(Terminal.system(), Terminal.system());
    }

    @Test
    void aNullPromptIsRefused() {
        assertThrows(NullPointerException.class, () -> Terminal.system().readLine(null));
        assertThrows(NullPointerException.class, () -> Terminal.system().readHidden(null));
    }

    @Test
    void pipedStreamsGiveNoTerminalNoColourAndNoAnswer() throws Exception {
        assertEquals(state(false), stateWith(Map.of()));
        assertEquals(state(false), stateWith(Map.of("TERM", "xterm")));
    }

    @Test
    void forceColorColoursAPipe() throws Exception {
        assertEquals(state(true), stateWith(Map.of("FORCE_COLOR", "1")));
    }

    @Test
    void eachStreamHoldsItsOwnTextInTheConsoleEncoding() throws Exception {
        List<String> encodings = List.of("-Dstdout.encoding=UTF-8", "-Dstderr.encoding=UTF-8");
        try (ChildJvm child = ChildJvm.start(
                Child.class, encodings, List.of("streams"), Map.of())) {
            assertEquals(0, child.awaitExit(), child.errorText());

            assertEquals(List.of("مرحبا"), linesOf(child.output()));
            assertEquals(List.of("تحذير"), linesOf(child.errorText()));
        }
    }

    @Test
    void aReaderThatIsGoneShowsInCheckErrorAndNowhereElse() throws Exception {
        try (ChildJvm child = ChildJvm.start(
                Child.class, List.of(), List.of("closed"), Map.of())) {
            child.awaitLine("first");
            child.closeOutput();
            child.write("\n");

            assertEquals(0, child.awaitExit(), child.errorText());
            assertEquals(List.of("error=true"), linesOf(child.errorText()));
        }
    }

    /** The program of the second JVM. */
    public static final class Child {

        private Child() {
        }

        /**
         * Writes what the scenario asks for. It flushes nothing itself.
         *
         * @param arguments the name of the scenario
         * @throws IOException if the standard input cannot be read
         */
        public static void main(String[] arguments) throws IOException {
            Terminal terminal = Terminal.system();
            PrintWriter output = terminal.output();
            switch (arguments[0]) {
                case "state":
                    output.println("interactive=" + terminal.isInteractive());
                    output.println("colorOutput=" + terminal.isColorOutput());
                    output.println("colorErrors=" + terminal.isColorErrors());
                    output.println("line=" + terminal.readLine("q "));
                    output.println("hidden=" + terminal.readHidden("q "));
                    break;
                case "streams":
                    output.println("مرحبا");
                    terminal.errors().print("تحذير\n");
                    break;
                case "closed":
                    output.println("first");
                    // Waits until the test has closed the reading side.
                    System.in.read();
                    output.println("second");
                    terminal.errors().println("error=" + output.checkError());
                    break;
                default:
                    throw new IllegalArgumentException(arguments[0]);
            }
        }
    }
}
