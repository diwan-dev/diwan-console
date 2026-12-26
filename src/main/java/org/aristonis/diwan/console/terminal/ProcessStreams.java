// --- about start ---
// desc: The writers of the process streams: the encoding of the console and a flush after every
//   finished line.
// outline: ProcessStreams, charsetOf, writer
// --- about end ---
package org.aristonis.diwan.console.terminal;

import java.io.FileDescriptor;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.OutputStreamWriter;
import java.io.PrintWriter;
import java.io.Writer;
import java.nio.charset.Charset;
import java.util.Arrays;
import java.util.function.Function;

/**
 * Makes the writers of the standard output and the standard error of the process.
 */
final class ProcessStreams {

    private ProcessStreams() {
    }

    /**
     * Finds the encoding of the console. JDK 19 and later name it in another property than the
     * versions before, so both are asked.
     *
     * @param stream {@code stdout} or {@code stderr}
     * @param property the lookup of a system property, which gives {@code null} for an unset one
     * @return the first encoding named that this JVM knows, else the default one
     */
    static Charset charsetOf(String stream, Function<String, String> property) {
        for (String key : Arrays.asList(
                stream + ".encoding", "sun." + stream + ".encoding", "native.encoding")) {
            Charset charset = known(property.apply(key));
            if (charset != null) {
                return charset;
            }
        }
        return Charset.defaultCharset();
    }

    /**
     * Makes a writer that writes to a descriptor itself and not through {@link System#out}, so
     * that {@link PrintWriter#checkError()} sees a reader that is gone. It flushes after every
     * text that holds a line feed.
     *
     * @param descriptor the stream to write to, which the writer never closes on its own
     * @param charset the encoding of the text
     * @return the writer
     */
    static PrintWriter writer(FileDescriptor descriptor, Charset charset) {
        return new PrintWriter(new LineWriter(
                new OutputStreamWriter(new FileOutputStream(descriptor), charset)));
    }

    private static Charset known(String name) {
        if (name == null) {
            return null;
        }
        try {
            return Charset.forName(name);
        } catch (IllegalArgumentException unknownName) {
            return null;
        }
    }

    // The autoflush of PrintWriter covers println and format only, not print("a\n").
    private static final class LineWriter extends Writer {

        private final Writer target;

        private LineWriter(Writer target) {
            this.target = target;
        }

        // Every other write method of Writer ends here.
        @Override
        public void write(char[] buffer, int offset, int length) throws IOException {
            target.write(buffer, offset, length);
            for (int index = offset; index < offset + length; index++) {
                if (buffer[index] == '\n') {
                    target.flush();
                    return;
                }
            }
        }

        @Override
        public void flush() throws IOException {
            target.flush();
        }

        @Override
        public void close() throws IOException {
            target.close();
        }
    }
}
