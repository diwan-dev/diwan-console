// --- about start ---
// desc: Tests that the discarding writer takes any text without error and is never shared.
// outline: DiscardWriterTest
// --- about end ---
package org.aristonis.diwan.console.internal.run;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.PrintWriter;
import org.junit.jupiter.api.Test;

class DiscardWriterTest {

    @Test
    void everyKindOfWriteAndAFlushLeaveNoError() {
        PrintWriter writer = DiscardWriter.printWriter();

        writer.println("text");
        writer.printf("%d rows%n", 3);
        writer.write('x');
        writer.append("more");
        writer.flush();

        assertFalse(writer.checkError());
    }

    @Test
    void closingOneWriterLeavesTheNextOneUsable() {
        PrintWriter first = DiscardWriter.printWriter();
        first.close();
        first.println("after close");
        PrintWriter second = DiscardWriter.printWriter();

        second.println("text");

        assertTrue(first.checkError());
        assertNotSame(first, second);
        assertFalse(second.checkError());
    }
}
