// --- about start ---
// desc: Test helper that runs a main class in a second JVM with a clean environment, reads both
//   its streams and never waits without a limit.
// outline: ChildJvm, start, write, awaitLine, closeOutput, kill, awaitExit, output, outputBytes,
//   errorText, close
// --- about end ---
package org.aristonis.diwan.console;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.TimeUnit;

/**
 * A second JVM for what one JVM cannot show: the end of the process, signals and real pipes. Every
 * wait ends after {@value #GUARD_SECONDS} seconds at the latest; the child is then destroyed by
 * force and the wait fails.
 */
public final class ChildJvm implements AutoCloseable {

    private static final int GUARD_SECONDS = 30;
    private static final int POLL_MILLIS = 5;
    private static final List<String> REMOVED = List.of("NO_COLOR", "FORCE_COLOR",
            "CLICOLOR_FORCE", "TERM", "LC_ALL", "JAVA_TOOL_OPTIONS", "JDK_JAVA_OPTIONS",
            "_JAVA_OPTIONS");

    private final Process process;
    private final ByteArrayOutputStream output = new ByteArrayOutputStream();
    private final ByteArrayOutputStream errors = new ByteArrayOutputStream();
    private final Thread outputReader;
    private final Thread errorReader;
    private volatile boolean isOutputClosing;

    private ChildJvm(Process process) {
        this.process = process;
        this.outputReader = new Thread(() -> drain(process.getInputStream(), output, true));
        this.errorReader = new Thread(() -> drain(process.getErrorStream(), errors, false));
        outputReader.setDaemon(true);
        errorReader.setDaemon(true);
        outputReader.start();
        errorReader.start();
    }

    /**
     * Starts a main class with the class path of this JVM. The variables that change what the
     * console or the child JVM does are removed from the inherited environment before the given
     * ones are set.
     *
     * @param main the public class with the {@code main} method
     * @param jvmArguments the arguments of the JVM, such as system properties
     * @param arguments the arguments of {@code main}
     * @param environment the variables to set
     * @return the running child
     * @throws IOException if the process cannot be started
     */
    public static ChildJvm start(Class<?> main, List<String> jvmArguments, List<String> arguments,
            Map<String, String> environment) throws IOException {
        List<String> command = new ArrayList<>();
        command.add(Path.of(System.getProperty("java.home"), "bin", "java").toString());
        command.addAll(jvmArguments);
        command.add("-cp");
        command.add(System.getProperty("java.class.path"));
        command.add(main.getName());
        command.addAll(arguments);
        ProcessBuilder builder = new ProcessBuilder(command);
        builder.environment().keySet()
                .removeIf(name -> REMOVED.contains(name) || name.startsWith("CONSOLE_"));
        builder.environment().putAll(environment);
        return new ChildJvm(builder.start());
    }

    /**
     * Writes a text to the standard input of the child, as UTF-8.
     *
     * @param text the text, with its line ends
     * @throws IOException if the child no longer reads
     */
    public void write(String text) throws IOException {
        OutputStream input = process.getOutputStream();
        input.write(text.getBytes(StandardCharsets.UTF_8));
        input.flush();
    }

    /**
     * Waits until the child has written exactly this text as a whole line to standard output.
     *
     * @param line the line without its line end
     * @throws InterruptedException if the waiting thread is interrupted
     * @throws AssertionError if the output ends or the guard time passes without the line
     */
    public void awaitLine(String line) throws InterruptedException {
        long start = System.nanoTime();
        while (true) {
            // Looked at before the text, so that a line written just before the end still counts.
            boolean isEnded = !outputReader.isAlive();
            if (("\n" + output().replace("\r", "")).contains("\n" + line + "\n")) {
                return;
            }
            if (isEnded || System.nanoTime() - start > TimeUnit.SECONDS.toNanos(GUARD_SECONDS)) {
                throw failure("no line " + line);
            }
            Thread.sleep(POLL_MILLIS);
        }
    }

    /**
     * Closes the reading side of the standard output, so that a later write of the child fails.
     * What the child wrote and was not read yet is lost.
     *
     * @throws InterruptedException if the waiting thread is interrupted
     * @throws AssertionError if the stream is not closed within the guard time
     */
    public void closeOutput() throws InterruptedException {
        isOutputClosing = true;
        join(outputReader);
    }

    /**
     * Sends the child the signal that {@code kill} sends by default. Unlike
     * {@link Process#destroy()} it leaves the pipes open, so the output can still be read.
     */
    public void kill() {
        process.toHandle().destroy();
    }

    /**
     * Waits for the child to end and for its streams to be read to their end.
     *
     * @return the exit status
     * @throws InterruptedException if the waiting thread is interrupted
     * @throws AssertionError if the child does not end within the guard time
     */
    public int awaitExit() throws InterruptedException {
        if (!process.waitFor(GUARD_SECONDS, TimeUnit.SECONDS)) {
            throw failure("the child did not end");
        }
        join(outputReader);
        join(errorReader);
        return process.exitValue();
    }

    /**
     * Returns the standard output read so far, read as UTF-8.
     *
     * @return the text
     */
    public String output() {
        return new String(outputBytes(), StandardCharsets.UTF_8);
    }

    /**
     * Returns the bytes of the standard output read so far.
     *
     * @return a copy of the bytes
     */
    public byte[] outputBytes() {
        return output.toByteArray();
    }

    /**
     * Returns the standard error read so far, read as UTF-8.
     *
     * @return the text
     */
    public String errorText() {
        return new String(errors.toByteArray(), StandardCharsets.UTF_8);
    }

    /** Destroys the child by force if it still runs. */
    @Override
    public void close() {
        process.destroyForcibly();
    }

    private void join(Thread reader) throws InterruptedException {
        reader.join(TimeUnit.SECONDS.toMillis(GUARD_SECONDS));
        if (reader.isAlive()) {
            throw failure("a stream of the child did not end");
        }
    }

    private AssertionError failure(String what) {
        process.destroyForcibly();
        return new AssertionError(
                what + "\nstdout:\n" + output() + "\nstderr:\n" + errorText());
    }

    // Reads only what is there: a thread blocked in read() would hold the stream, and
    // closeOutput() could not close it until the child wrote again.
    private void drain(InputStream stream, ByteArrayOutputStream sink, boolean isClosable) {
        byte[] buffer = new byte[4096];
        try (InputStream source = stream) {
            while (!(isClosable && isOutputClosing)) {
                // Asked first: what a child wrote before it ended is then already in the pipe.
                boolean isRunning = process.isAlive();
                if (source.available() > 0) {
                    int count = source.read(buffer);
                    if (count > 0) {
                        sink.write(buffer, 0, count);
                    }
                } else if (isRunning) {
                    Thread.sleep(POLL_MILLIS);
                } else {
                    return;
                }
            }
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }
}
