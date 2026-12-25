// --- about start ---
// desc: A writer that drops all text, for quiet and silent runs.
// outline: DiscardWriter (printWriter, write, flush, close)
// --- about end ---
package org.aristonis.diwan.console.internal.run;

import java.io.PrintWriter;
import java.io.Writer;

/**
 * Drops all text written to it.
 *
 * <p>{@code Writer.nullWriter()} is not used, because Android API 28 does not have it.
 *
 * <p>Thread safety: holds no state, so it is safe to share.
 */
public final class DiscardWriter extends Writer {

    private DiscardWriter() {
    }

    /**
     * Returns a new writer that drops all text. It is never shared, because a command that
     * closes it would leave the next user with a closed {@link PrintWriter}.
     *
     * @return the new writer
     */
    public static PrintWriter printWriter() {
        return new PrintWriter(new DiscardWriter());
    }

    @Override
    public void write(char[] buffer, int offset, int length) {
        // Dropping the text is the job of this class.
    }

    @Override
    public void flush() {
        // Nothing is held back.
    }

    @Override
    public void close() {
        // Nothing to release.
    }
}
