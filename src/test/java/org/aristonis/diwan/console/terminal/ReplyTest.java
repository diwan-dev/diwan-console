// --- about start ---
// desc: Tests Reply: the three states, the value of an answer and the text form without it.
// outline: ReplyTest
// --- about end ---
package org.aristonis.diwan.console.terminal;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class ReplyTest {

    private static final String MARKER = "MARK-7f3a";

    @Test
    void anAnswerHoldsTheGivenValue() {
        char[] value = MARKER.toCharArray();

        Reply<char[]> reply = Reply.answer(value);

        assertTrue(reply.isAnswer());
        assertFalse(reply.isEnd());
        assertFalse(reply.isInterrupted());
        assertSame(value, reply.value());
    }

    @Test
    void theEndOfTheInputHasNoValue() {
        Reply<String> reply = Reply.end();

        assertTrue(reply.isEnd());
        assertFalse(reply.isAnswer());
        assertFalse(reply.isInterrupted());
        assertThrows(IllegalStateException.class, reply::value);
    }

    @Test
    void anInterruptionHasNoValue() {
        Reply<String> reply = Reply.interrupted();

        assertTrue(reply.isInterrupted());
        assertFalse(reply.isAnswer());
        assertFalse(reply.isEnd());
        assertThrows(IllegalStateException.class, reply::value);
    }

    @Test
    void anAnswerWithoutAValueIsRefused() {
        assertThrows(NullPointerException.class, () -> Reply.answer(null));
    }

    @Test
    void theTextFormGivesTheStateOnly() {
        assertEquals("Reply[answer]", Reply.answer(MARKER).toString());
        assertEquals("Reply[end]", Reply.end().toString());
        assertEquals("Reply[interrupted]", Reply.interrupted().toString());
    }
}
