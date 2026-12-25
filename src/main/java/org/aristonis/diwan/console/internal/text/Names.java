// --- about start ---
// desc: The name forms of diwan-console: command names and aliases, input names and short
//   names. Each check is one character scan, never a regular expression.
// outline: Names, isCommandName, isInputName, isShortName, isJoinedParts, isAsciiLetterOrDigit,
//   isInRange
// --- about end ---
package org.aristonis.diwan.console.internal.text;

import java.util.Objects;

/**
 * Checks names of a command, an input and a short option against the forms Diwan accepts.
 *
 * <p>Each check reads the text once, from start to end, in a loop. No regular expression is
 * used, so a name of any length is checked without a stack overflow.
 */
public final class Names {

    private static final String NAME = "name";
    private static final char COLON = ':';
    private static final String COMMAND_SEPARATORS = ".-_";
    private static final String INPUT_SEPARATORS = "-";

    private Names() {
    }

    /**
     * Tells whether a text has the form of a command name or of a command alias.
     *
     * <p>The text is ASCII letters and digits in parts joined by one dot, dash or underscore.
     * It may hold one colon that splits a group from an action; each side has the same form,
     * so the group and the action are both required. Case counts: {@code migrate} and
     * {@code Migrate} are different names. The text is never trimmed.
     *
     * @param name the text to check
     * @return {@code true} when {@code name} has the form of a command name
     * @throws NullPointerException if {@code name} is {@code null}
     */
    public static boolean isCommandName(String name) {
        Objects.requireNonNull(name, NAME);
        int colon = name.indexOf(COLON);
        if (colon < 0) {
            return isJoinedParts(name, 0, name.length(), COMMAND_SEPARATORS, true);
        }
        return name.indexOf(COLON, colon + 1) < 0
                && isJoinedParts(name, 0, colon, COMMAND_SEPARATORS, true)
                && isJoinedParts(name, colon + 1, name.length(), COMMAND_SEPARATORS, true);
    }

    /**
     * Tells whether a text has the form of an input name.
     *
     * <p>The text starts with a lower-case ASCII letter, then holds lower-case ASCII letters and
     * digits in parts joined by one dash. Upper case, underscores and dots are refused.
     *
     * @param name the text to check
     * @return {@code true} when {@code name} has the form of an input name
     * @throws NullPointerException if {@code name} is {@code null}
     */
    public static boolean isInputName(String name) {
        Objects.requireNonNull(name, NAME);
        return !name.isEmpty()
                && isInRange(name.charAt(0), 'a', 'z')
                && isJoinedParts(name, 0, name.length(), INPUT_SEPARATORS, false);
    }

    /**
     * Tells whether a character has the form of a short option name.
     *
     * <p>A short name is one ASCII letter or digit, in either case.
     *
     * @param name the character to check
     * @return {@code true} when {@code name} is an ASCII letter or digit
     */
    public static boolean isShortName(char name) {
        return isAsciiLetterOrDigit(name, true);
    }

    // An empty range is refused, so a missing group or action is refused with it.
    private static boolean isJoinedParts(String text, int from, int to, String separators,
            boolean allowUpperCase) {
        boolean inPart = false;
        for (int i = from; i < to; i++) {
            char c = text.charAt(i);
            if (isAsciiLetterOrDigit(c, allowUpperCase)) {
                inPart = true;
            } else if (inPart && separators.indexOf(c) >= 0) {
                inPart = false;
            } else {
                return false;
            }
        }
        return inPart;
    }

    private static boolean isAsciiLetterOrDigit(char c, boolean allowUpperCase) {
        return isInRange(c, 'a', 'z')
                || isInRange(c, '0', '9')
                || allowUpperCase && isInRange(c, 'A', 'Z');
    }

    private static boolean isInRange(char c, char low, char high) {
        return c >= low && c <= high;
    }
}
