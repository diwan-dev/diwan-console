// --- about start ---
// desc: The fixed rules that decide from the environment whether a stream takes colour codes.
// outline: ColorRule, takesColor
// --- about end ---
package org.aristonis.diwan.console.terminal;

import java.util.function.Function;

/**
 * Decides whether the process terminal takes colour codes. It asks nothing about the operating
 * system, so one environment gives one answer everywhere.
 */
final class ColorRule {

    private ColorRule() {
    }

    /**
     * Applies the rules in their order: what the person asked for first, then what the terminal
     * can do. An empty variable counts as not set.
     *
     * @param environment the lookup of an environment variable, which gives {@code null} for an
     *     unset one
     * @param hasTerminal whether there is a terminal
     * @return {@code true} if colour codes are to be written
     */
    static boolean takesColor(Function<String, String> environment, boolean hasTerminal) {
        if (isSet(environment, "NO_COLOR")) {
            return false;
        }
        if (isSet(environment, "FORCE_COLOR")) {
            return true;
        }
        if (!hasTerminal || "dumb".equals(environment.apply("TERM"))) {
            return false;
        }
        // An old Windows console prints the codes as text and shows none of these signs.
        return isSet(environment, "TERM")
                || isSet(environment, "WT_SESSION")
                || isSet(environment, "ANSICON")
                || "ON".equals(environment.apply("ConEmuANSI"))
                || "vscode".equals(environment.apply("TERM_PROGRAM"));
    }

    private static boolean isSet(Function<String, String> environment, String name) {
        String value = environment.apply(name);
        return value != null && !value.isEmpty();
    }
}
