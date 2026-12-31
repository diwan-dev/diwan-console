// --- about start ---
// desc: Removes from a text the characters that could change the screen, line by line.
// outline: Cleaning, lines, cleaned, isDirectionOverride
// --- about end ---
package org.aristonis.diwan.console.internal.text;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Makes a text safe to show on a screen.
 */
public final class Cleaning {

    private Cleaning() {
    }

    /**
     * Splits a text at its line breaks and cleans each line. A tab becomes one space. Control
     * characters and the characters {@code U+202A} to {@code U+202E} and {@code U+2066} to
     * {@code U+2069}, which override the direction of text, are removed. Joiners and direction
     * marks stay, because Arabic text and emoji need them.
     *
     * @param text the text
     * @return the cleaned lines, every empty line kept; an unmodifiable list
     * @throws NullPointerException if {@code text} is {@code null}
     */
    public static List<String> lines(String text) {
        List<String> lines = new ArrayList<>();
        // A line break is itself a control character, so the split has to come first.
        for (String line : LineBreaks.allLines(text)) {
            lines.add(cleaned(line));
        }
        return Collections.unmodifiableList(lines);
    }

    private static String cleaned(String line) {
        StringBuilder cleaned = new StringBuilder(line.length());
        for (int i = 0; i < line.length(); i++) {
            char c = line.charAt(i);
            if (c == '\t') {
                cleaned.append(' ');
            } else if (!Character.isISOControl(c) && !isDirectionOverride(c)) {
                cleaned.append(c);
            }
        }
        return cleaned.toString();
    }

    private static boolean isDirectionOverride(char c) {
        return c >= '\u202A' && c <= '\u202E' || c >= '\u2066' && c <= '\u2069';
    }
}
