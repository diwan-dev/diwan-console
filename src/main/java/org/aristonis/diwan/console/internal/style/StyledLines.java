// --- about start ---
// desc: Prints the text of a status line, with or without the colour of its style.
// outline: StyledLines, print
// --- about end ---
package org.aristonis.diwan.console.internal.style;

import java.io.PrintWriter;
import java.util.Objects;
import org.aristonis.diwan.console.internal.text.Cleaning;

/**
 * Prints status lines.
 */
public final class StyledLines {

    private static final String CODE_START = "\u001B[";
    private static final char CODE_END = 'm';
    private static final String RESET = CODE_START + "0" + CODE_END;

    private StyledLines() {
    }

    /**
     * Prints a text as one or more lines, cleaned as by {@link Cleaning#lines}. With colour, each
     * line that is not empty starts with the code of the style and ends with the reset code.
     *
     * @param text the text
     * @param style the kind of line
     * @param color whether the writer takes colour
     * @param writer the writer of the lines
     * @throws NullPointerException if {@code text}, {@code style} or {@code writer} is
     *     {@code null}
     */
    public static void print(String text, LineStyle style, boolean color, PrintWriter writer) {
        Objects.requireNonNull(style, "style");
        Objects.requireNonNull(writer, "writer");
        for (String line : Cleaning.lines(text)) {
            // One call for the whole line, so that another thread cannot write inside it.
            writer.println(color && !line.isEmpty()
                    ? CODE_START + style.code() + CODE_END + line + RESET
                    : line);
        }
    }
}
