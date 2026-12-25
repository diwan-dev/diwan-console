// --- about start ---
// desc: The option names, long and short, that are kept for the library.
// outline: ReservedOptions, isReserved
// --- about end ---
package org.aristonis.diwan.console.input;

import java.util.Arrays;
import java.util.HashSet;
import java.util.Set;

/**
 * Knows the option names that a command may not declare, because the library keeps them for its
 * own options. Case counts.
 */
final class ReservedOptions {

    private static final Set<String> LONG_NAMES = new HashSet<>(Arrays.asList(
            "help", "quiet", "verbose", "vv", "vvv", "no-interaction", "ansi", "no-ansi",
            "version", "silent", "env"));

    private static final String SHORT_NAMES = "hqvnV";

    private ReservedOptions() {
    }

    static boolean isReserved(String longName) {
        return LONG_NAMES.contains(longName);
    }

    static boolean isReserved(char shortName) {
        return SHORT_NAMES.indexOf(shortName) >= 0;
    }
}
