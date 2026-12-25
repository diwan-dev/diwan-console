// --- about start ---
// desc: The levels of how much a run shows, from quiet to debug.
// outline: Verbosity
// --- about end ---
package org.aristonis.diwan.console;

/**
 * How much a run shows.
 *
 * <p>The levels are declared from the one that shows the least to the one that shows the most, so
 * {@code compareTo} orders them by that. The words that choose a level stand before the first
 * {@code --} and are matched exactly. {@link #QUIET} wins over every verbose word, and among the
 * verbose words the highest one wins.
 *
 * <p>Later versions can add levels, so a {@code switch} over the levels needs a {@code default}
 * branch.
 */
public enum Verbosity {

    /**
     * The results are dropped, while warnings and errors are still written. Chosen with
     * {@code -q} or {@code --quiet}.
     */
    QUIET,

    /** The level of a run when no word chooses one. */
    NORMAL,

    /** More than normal, chosen with {@code -v} or {@code --verbose}. */
    VERBOSE,

    /** More than verbose, chosen with {@code -vv}. */
    VERY_VERBOSE,

    /** Everything, chosen with {@code -vvv}. */
    DEBUG
}
