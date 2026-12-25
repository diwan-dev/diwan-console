// --- about start ---
// desc: Tests the nesting level and the terminate mark, per thread and per object.
// outline: CallDepthTest, onOtherThread
// --- about end ---
package org.aristonis.diwan.console.internal.kernel;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import org.aristonis.diwan.console.exception.DiwanConsoleCallTooDeepException;
import org.junit.jupiter.api.Test;

class CallDepthTest {

    private static final int LIMIT = 16;
    private static final long LIMIT_SECONDS = 10;

    private final CallDepth depth = new CallDepth();

    @Test
    void sixteenLevelsRunAndTheSeventeenthIsRefusedWithoutCounting() {
        for (int level = 1; level <= LIMIT; level++) {
            assertEquals(level, depth.enter("loop", LIMIT));
        }

        DiwanConsoleCallTooDeepException refused = assertThrows(
                DiwanConsoleCallTooDeepException.class, () -> depth.enter("loop", LIMIT));

        assertEquals("loop", refused.command());
        assertEquals(LIMIT, refused.limit());
        depth.leave();
        assertEquals(LIMIT, depth.enter("loop", LIMIT));
    }

    @Test
    void theRefusalNamesTheGivenLimit() {
        depth.enter("a", 2);
        depth.enter("a", 2);

        DiwanConsoleCallTooDeepException refused = assertThrows(
                DiwanConsoleCallTooDeepException.class, () -> depth.enter("b", 2));

        assertEquals("b", refused.command());
        assertEquals(2, refused.limit());
    }

    @Test
    void leavingCountsBackUntilNothingIsInside() {
        assertFalse(depth.isInside());
        depth.enter("a", LIMIT);
        depth.enter("a", LIMIT);

        depth.leave();
        assertTrue(depth.isInside());
        depth.leave();

        assertFalse(depth.isInside());
        assertEquals(1, depth.enter("a", LIMIT));
    }

    @Test
    void theCountIsRightAfterAnErrorInAnInnerLevel() {
        depth.enter("outer", LIMIT);

        assertThrows(AssertionError.class, () -> {
            depth.enter("inner", LIMIT);
            try {
                throw new AssertionError();
            } finally {
                depth.leave();
            }
        });

        assertEquals(2, depth.enter("inner", LIMIT));
    }

    @Test
    void anotherThreadStartsAtTheFirstLevel() throws Exception {
        depth.enter("a", LIMIT);
        depth.enter("a", LIMIT);
        depth.mark();

        onOtherThread(() -> {
            assertFalse(depth.isInside());
            assertFalse(depth.takeMark());
            assertEquals(1, depth.enter("a", LIMIT));
            return null;
        });

        assertEquals(3, depth.enter("a", LIMIT));
        assertTrue(depth.takeMark());
    }

    @Test
    void eachObjectCountsOnItsOwn() {
        CallDepth other = new CallDepth();
        depth.enter("a", LIMIT);
        depth.mark();

        assertFalse(other.isInside());
        assertFalse(other.takeMark());
        assertEquals(1, other.enter("a", LIMIT));
    }

    @Test
    void aReusedThreadStartsAgainAfterTheLastLevelEnded() throws Exception {
        ExecutorService pool = Executors.newSingleThreadExecutor();
        try {
            pool.submit(() -> {
                depth.enter("a", LIMIT);
                depth.leave();
            }).get(LIMIT_SECONDS, TimeUnit.SECONDS);

            Callable<Integer> next = () -> {
                assertFalse(depth.isInside());
                return depth.enter("a", LIMIT);
            };

            assertEquals(1, pool.submit(next).get(LIMIT_SECONDS, TimeUnit.SECONDS));
        } finally {
            pool.shutdownNow();
        }
    }

    @Test
    void theMarkIsTakenOnce() {
        assertFalse(depth.takeMark());

        depth.mark();

        assertTrue(depth.takeMark());
        assertFalse(depth.takeMark());
    }

    @Test
    void aClearedMarkIsNotTaken() {
        depth.mark();

        depth.clearMark();

        assertFalse(depth.takeMark());
    }

    private static <T> T onOtherThread(Callable<T> task) throws Exception {
        ExecutorService thread = Executors.newSingleThreadExecutor();
        try {
            return thread.submit(task).get(LIMIT_SECONDS, TimeUnit.SECONDS);
        } finally {
            thread.shutdownNow();
        }
    }
}
