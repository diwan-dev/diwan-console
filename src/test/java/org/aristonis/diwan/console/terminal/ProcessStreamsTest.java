// --- about start ---
// desc: Tests ProcessStreams: the order of the encoding properties, the flush at a line feed and
//   the error state of a writer whose stream is gone.
// outline: ProcessStreamsTest
// --- about end ---
package org.aristonis.diwan.console.terminal;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.FileOutputStream;
import java.io.IOException;
import java.io.PrintWriter;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class ProcessStreamsTest {

    private static Charset charsetFor(Map<String, String> properties) {
        return ProcessStreams.charsetOf("stderr", properties::get);
    }

    @Test
    void theEncodingPropertiesAreAskedInOrder() {
        Map<String, String> properties = new HashMap<>(Map.of(
                "stderr.encoding", "UTF-16LE",
                "sun.stderr.encoding", "UTF-16BE",
                "native.encoding", "US-ASCII",
                "stdout.encoding", "ISO-8859-1"));

        assertEquals(StandardCharsets.UTF_16LE, charsetFor(properties));
        properties.remove("stderr.encoding");
        assertEquals(StandardCharsets.UTF_16BE, charsetFor(properties));
        properties.remove("sun.stderr.encoding");
        assertEquals(StandardCharsets.US_ASCII, charsetFor(properties));
        properties.remove("native.encoding");
        assertEquals(Charset.defaultCharset(), charsetFor(properties));
    }

    @Test
    void anUnknownOrIllegalNameFallsThroughToTheNext() {
        assertEquals(StandardCharsets.UTF_16BE, charsetFor(Map.of(
                "stderr.encoding", "no-such-charset",
                "sun.stderr.encoding", "UTF-16BE")));
        assertEquals(StandardCharsets.US_ASCII, charsetFor(Map.of(
                "stderr.encoding", "",
                "sun.stderr.encoding", "not a name",
                "native.encoding", "US-ASCII")));
    }

    @Test
    void aLineFeedSendsTheTextAtOnce(@TempDir Path folder) throws IOException {
        Path file = folder.resolve("out");
        try (FileOutputStream stream = new FileOutputStream(file.toFile())) {
            PrintWriter writer = ProcessStreams.writer(stream.getFD(), StandardCharsets.UTF_8);

            writer.print("a");
            assertEquals("", Files.readString(file));
            writer.print("b\nc");
            assertEquals("ab\nc", Files.readString(file));
            writer.print('\n');
            assertEquals("ab\nc\n", Files.readString(file));
            writer.println("مرحبا");
            assertEquals("ab\nc\nمرحبا" + System.lineSeparator(), Files.readString(file));
        }
    }

    @Test
    void aStreamThatIsGoneShowsInCheckError(@TempDir Path folder) throws IOException {
        FileOutputStream stream = new FileOutputStream(folder.resolve("out").toFile());
        PrintWriter writer = ProcessStreams.writer(stream.getFD(), StandardCharsets.UTF_8);
        stream.close();

        writer.println("a");

        assertTrue(writer.checkError());
    }
}
