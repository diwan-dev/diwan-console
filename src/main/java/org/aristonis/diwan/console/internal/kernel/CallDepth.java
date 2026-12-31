// --- about start ---
// desc: Counts the nested command calls of each thread and holds its mark for terminate.
// outline: CallDepth, enter, leave, isInside, clearMark, mark, takeMark
// --- about end ---
package org.aristonis.diwan.console.internal.kernel;

import org.aristonis.diwan.console.exception.DiwanConsoleCallTooDeepException;

/**
 * The nesting level and the terminate mark of the current thread, for one kernel.
 *
 * <p>Each thread has its own values and each instance its own counts, so instances are safe to
 * share between threads. The top-level call is level 1.
 */
final class CallDepth {

    // Removed rather than set to zero or false, so a pooled thread keeps no value of the kernel.
    private final ThreadLocal<Integer> levels = new ThreadLocal<>();
    private final ThreadLocal<Boolean> marks = new ThreadLocal<>();

    /**
     * Counts one more level on the current thread.
     *
     * @param command the name of the called command, safe to show, or the empty text
     * @param limit the number of levels allowed
     * @return the new level
     * @throws DiwanConsoleCallTooDeepException if the new level would pass {@code limit}; the
     *     call is then not counted
     * @throws NullPointerException if the call is refused and {@code command} is {@code null}
     */
    int enter(String command, int limit) {
        Integer current = levels.get();
        int next = current == null ? 1 : current + 1;
        if (next > limit) {
            throw new DiwanConsoleCallTooDeepException(command, limit);
        }
        levels.set(next);
        return next;
    }

    /** Counts one level back on the current thread, after a successful {@code enter}. */
    void leave() {
        Integer current = levels.get();
        if (current == null || current == 1) {
            levels.remove();
        } else {
            levels.set(current - 1);
        }
    }

    /**
     * Tells whether a command runs on the current thread.
     *
     * @return {@code true} between the first level entered and the last one left
     */
    boolean isInside() {
        return levels.get() != null;
    }

    /** Removes the mark of the current thread. */
    void clearMark() {
        marks.remove();
    }

    /** Marks the current thread as having a run that terminate has to end. */
    void mark() {
        marks.set(Boolean.TRUE);
    }

    /**
     * Takes the mark of the current thread away.
     *
     * @return whether the thread had the mark
     */
    boolean takeMark() {
        boolean marked = marks.get() != null;
        marks.remove();
        return marked;
    }
}
