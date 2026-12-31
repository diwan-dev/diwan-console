// --- about start ---
// desc: What an input accepts: a label, how one typed word is read and, for a fixed set, the
//   allowed words.
// outline: ValueType, label, read, words, Reader
// --- about end ---
package org.aristonis.diwan.console.input;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Turns one typed word into a value of one type, or refuses it.
 *
 * <p>One instance is shared by every run of a command and by every thread, so an implementation
 * keeps no state. It should not do slow or outside work, such as reading a file or calling a
 * service. The text of an exception it throws is never shown; only the class name of an
 * exception of {@link #read} is kept.
 *
 * <p>{@link Values} holds the types that Diwan ships and makes one from a function.
 *
 * @param <T> the type of the value
 */
public interface ValueType<T> {

    /**
     * Returns the short name of what is accepted, such as {@code integer}.
     *
     * <p>It is shown when a word is refused, so it is a fixed text and never holds a word that
     * was read.
     *
     * @return the label, shown to the user
     */
    String label();

    /**
     * Reads one typed word.
     *
     * @param text the typed word, never {@code null}; it may be empty
     * @return the value; {@code null} counts as wrong input
     * @throws Exception if the word is not accepted
     */
    T read(String text) throws Exception;

    /**
     * Returns every word this type accepts, when they form a fixed set.
     *
     * <p>They are shown when a word is refused, so they never hold a word that was read.
     *
     * @implSpec The default returns an empty unmodifiable list, which means the accepted words
     *     are not a fixed set.
     * @return an unmodifiable list of the words, in order; empty when there is no fixed set
     */
    default List<String> words() {
        // Wrapped rather than Collections.emptyList(), which lets sort and clear pass silently.
        return Collections.unmodifiableList(new ArrayList<>());
    }

    /**
     * The reading step of a value type, as a function.
     *
     * @param <T> the type of the value
     */
    @FunctionalInterface
    interface Reader<T> {

        /**
         * Reads one typed word.
         *
         * @param text the typed word, never {@code null}; it may be empty
         * @return the value; {@code null} counts as wrong input
         * @throws Exception if the word is not accepted
         */
        T read(String text) throws Exception;
    }
}
