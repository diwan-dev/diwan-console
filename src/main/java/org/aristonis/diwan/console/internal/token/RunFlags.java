// --- about start ---
// desc: The help, version, verbosity and no-interaction flags among the words of a run; not
//   exported.
// outline: RunFlags, HELP_WORDS, VERSION_WORDS, of, isHelp, isVersion, isNoInteraction, level,
//   isRunWord
// --- about end ---
package org.aristonis.diwan.console.internal.token;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Objects;
import org.aristonis.diwan.console.Verbosity;

/**
 * The flags that every run understands, read from its words.
 *
 * <p>Only the words before the first {@code --} count, and a word is a flag only when it is
 * exactly one of the flag words. An instance is immutable and safe to share between threads.
 */
public final class RunFlags {

    /** The words that ask for help; unmodifiable. */
    public static final List<String> HELP_WORDS =
            Collections.unmodifiableList(Arrays.asList("--help", "-h"));

    /** The words that ask for the version; unmodifiable. */
    public static final List<String> VERSION_WORDS =
            Collections.unmodifiableList(Arrays.asList("--version", "-V"));

    private static final List<String> NO_INTERACTION_WORDS =
            Collections.unmodifiableList(Arrays.asList("--no-interaction", "-n"));

    private static final String END_OF_OPTIONS = "--";

    private final boolean help;
    private final boolean version;
    private final boolean noInteraction;
    // Null when no word chooses a level, so that the outer level applies.
    private final Verbosity own;

    private RunFlags(boolean help, boolean version, boolean noInteraction, Verbosity own) {
        this.help = help;
        this.version = version;
        this.noInteraction = noInteraction;
        this.own = own;
    }

    /**
     * Reads the flags among the words of a run. The list is read during the call only.
     *
     * @param tokens the words after the command name
     * @return the flags found before the first {@code --}
     * @throws NullPointerException if the list, or a word before the first {@code --}, is
     *     {@code null}
     */
    public static RunFlags of(List<String> tokens) {
        boolean help = false;
        boolean version = false;
        boolean noInteraction = false;
        Verbosity own = null;
        for (String token : tokens) {
            String word = Objects.requireNonNull(token, "token");
            if (word.equals(END_OF_OPTIONS)) {
                break;
            }
            help |= HELP_WORDS.contains(word);
            version |= VERSION_WORDS.contains(word);
            noInteraction |= NO_INTERACTION_WORDS.contains(word);
            own = strongest(own, levelOf(word));
        }
        return new RunFlags(help, version, noInteraction, own);
    }

    /**
     * Tells whether help is asked for.
     *
     * @return {@code true} if one of {@link #HELP_WORDS} was found
     */
    public boolean isHelp() {
        return help;
    }

    /**
     * Tells whether the version is asked for. Help wins when both are asked for.
     *
     * @return {@code true} if one of {@link #VERSION_WORDS} was found and none of
     *     {@link #HELP_WORDS}
     */
    public boolean isVersion() {
        return version && !help;
    }

    /**
     * Tells whether the words forbid asking a question.
     *
     * @return {@code true} if {@code -n} or {@code --no-interaction} was found
     */
    public boolean isNoInteraction() {
        return noInteraction;
    }

    /**
     * Returns the level of the run. A quiet outer level stays quiet, so that a command called
     * from a quiet run cannot write results again.
     *
     * @param outer the level that applies when the words choose none
     * @return {@link Verbosity#QUIET} if the outer level is quiet, else the level the words
     *     choose, else the outer level
     * @throws NullPointerException if {@code outer} is {@code null}
     */
    public Verbosity level(Verbosity outer) {
        Objects.requireNonNull(outer, "outer");
        if (outer == Verbosity.QUIET || own == null) {
            return outer;
        }
        return own;
    }

    // A run word is for the run as a whole, so it is never an input of the command.
    static boolean isRunWord(String word) {
        return levelOf(word) != null || NO_INTERACTION_WORDS.contains(word);
    }

    private static Verbosity levelOf(String word) {
        switch (word) {
            case "-q":
            case "--quiet":
                return Verbosity.QUIET;
            case "-v":
            case "--verbose":
                return Verbosity.VERBOSE;
            case "-vv":
                return Verbosity.VERY_VERBOSE;
            case "-vvv":
                return Verbosity.DEBUG;
            default:
                return null;
        }
    }

    // Quiet wins over every verbose level, although it is declared below them.
    private static Verbosity strongest(Verbosity found, Verbosity next) {
        if (found == Verbosity.QUIET || next == null) {
            return found;
        }
        if (found == null || next == Verbosity.QUIET || next.compareTo(found) > 0) {
            return next;
        }
        return found;
    }
}
