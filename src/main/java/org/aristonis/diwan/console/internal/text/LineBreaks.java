// --- about start ---
// desc: What counts as a line break in a text of a developer, for the texts printed on lines.
// outline: LineBreaks, oneLine, lines, allLines
// --- about end ---
package org.aristonis.diwan.console.internal.text;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Objects;
import java.util.regex.Pattern;

/**
 * Joins or splits a text at its line breaks.
 *
 * <p>A line break is {@code \r\n}, taken as one, or a single {@code \n}, {@code \r}, vertical
 * tab, form feed, {@code U+0085}, {@code U+2028} or {@code U+2029}.
 */
public final class LineBreaks {

    // Spelled out, because not every regular expression engine knows the class for line breaks.
    private static final Pattern LINE_BREAK =
            Pattern.compile("\r\n|[\n\r\u000B\f\u0085\u2028\u2029]");

    private LineBreaks() {
    }

    /**
     * Puts a text on one line.
     *
     * @param text the text
     * @return the text with each line break replaced by one space
     * @throws NullPointerException if {@code text} is {@code null}
     */
    public static String oneLine(String text) {
        Objects.requireNonNull(text, "text");
        return LINE_BREAK.matcher(text).replaceAll(" ");
    }

    /**
     * Splits a text into its lines.
     *
     * @param text the text
     * @return the lines without their breaks, empty lines at the end left out; an unmodifiable
     *     list
     * @throws NullPointerException if {@code text} is {@code null}
     */
    public static List<String> lines(String text) {
        Objects.requireNonNull(text, "text");
        return Collections.unmodifiableList(Arrays.asList(LINE_BREAK.split(text)));
    }

    /**
     * Splits a text into all of its lines.
     *
     * @param text the text
     * @return the lines without their breaks, empty lines at the end kept, so a break at the end
     *     gives an empty last line and an empty text gives one empty line; an unmodifiable list
     * @throws NullPointerException if {@code text} is {@code null}
     */
    public static List<String> allLines(String text) {
        Objects.requireNonNull(text, "text");
        return Collections.unmodifiableList(Arrays.asList(LINE_BREAK.split(text, -1)));
    }
}
