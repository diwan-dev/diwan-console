// --- about start ---
// desc: The terminal of the process: writers over the process streams, colour from the
//   environment and reads from the console of the JVM.
// outline: SystemTerminal, instance, output, errors, isColorOutput, isColorErrors, isInteractive,
//   readLine, readHidden
// --- about end ---
package org.aristonis.diwan.console.terminal;

import java.io.Console;
import java.io.FileDescriptor;
import java.io.PrintWriter;
import java.util.Objects;
import java.util.function.Function;
import org.aristonis.diwan.console.internal.tty.JdkConsole;

/**
 * The one {@link Terminal} of the process, given by {@link Terminal#system()}. It holds nothing of
 * a run.
 *
 * <p>No method takes the monitor of this object, which the console holds while a question is open.
 */
final class SystemTerminal implements Terminal {

    private static final long END_OF_INPUT_DELAY_MILLIS = 100;

    private final PrintWriter output = writerOf("stdout", FileDescriptor.out);
    private final PrintWriter errors = writerOf("stderr", FileDescriptor.err);

    private SystemTerminal() {
    }

    static SystemTerminal instance() {
        return Instance.VALUE;
    }

    @Override
    public PrintWriter output() {
        return output;
    }

    @Override
    public PrintWriter errors() {
        return errors;
    }

    // The JVM cannot tell which of the two streams is redirected, so both get one answer.
    @Override
    public boolean isColorOutput() {
        return ColorRule.takesColor(System::getenv, isInteractive());
    }

    @Override
    public boolean isColorErrors() {
        return isColorOutput();
    }

    @Override
    public boolean isInteractive() {
        return Terminals.CONSOLE != null;
    }

    @Override
    public Reply<String> readLine(String prompt) {
        return read(prompt, console -> console.readLine("%s", prompt));
    }

    @Override
    public Reply<char[]> readHidden(String prompt) {
        return read(prompt, console -> console.readPassword("%s", prompt));
    }

    private static <T> Reply<T> read(String prompt, Function<Console, T> reader) {
        Objects.requireNonNull(prompt, "prompt");
        Console console = Terminals.CONSOLE;
        if (console == null) {
            return Reply.end();
        }
        T typed = reader.apply(console);
        if (typed == null) {
            delayEndOfInput();
            return Reply.end();
        }
        return Reply.answer(typed);
    }

    // Ctrl+C can end a read before the shutdown hook has marked the stop, and the end of the
    // input could then take a default.
    private static void delayEndOfInput() {
        try {
            Thread.sleep(END_OF_INPUT_DELAY_MILLIS);
        } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
        }
    }

    private static PrintWriter writerOf(String stream, FileDescriptor descriptor) {
        return ProcessStreams.writer(
                descriptor, ProcessStreams.charsetOf(stream, System::getProperty));
    }

    private static final class Instance {

        private static final SystemTerminal VALUE = new SystemTerminal();
    }

    // Apart from Instance: whoever owns the process gets the terminal first and prepares the
    // console afterwards, so the console must not be asked for before it is needed.
    private static final class Terminals {

        private static final Console CONSOLE = find();

        private static Console find() {
            Console console = System.console();
            // A stand-in reads System.in, where a piped text would answer a question.
            return console == null || JdkConsole.isStandIn(System::getProperty) ? null : console;
        }
    }
}
