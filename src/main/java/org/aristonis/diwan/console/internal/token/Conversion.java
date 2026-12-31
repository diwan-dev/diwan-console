// --- about start ---
// desc: The one way a typed word becomes a value: the value or a refusal, and the words that tell
//   what was expected; not exported.
// outline: Conversion, of, isAccepted, value, causeType, expectedOf
// --- about end ---
package org.aristonis.diwan.console.internal.token;

import java.util.List;
import java.util.Objects;
import org.aristonis.diwan.console.input.ValueType;

/**
 * The outcome of reading one typed word with a value type.
 *
 * <p>It never keeps the word or the failure of the type, whose text may hold the word. The class
 * has no {@code toString} of its own, so it never prints a value. An instance never changes; it
 * is as safe to share between threads as its value.
 */
public final class Conversion {

    // Null when the word was refused.
    private final Object value;
    private final String causeType;

    private Conversion(Object value, String causeType) {
        this.value = value;
        this.causeType = causeType;
    }

    /**
     * Reads a typed word with a value type.
     *
     * <p>An exception of the type, or a {@code null} value, is a refusal. An {@link Error} passes
     * through. If the type throws {@link InterruptedException}, the interrupt flag of the thread
     * is set again.
     *
     * @param type the type that reads the word
     * @param text the typed word
     * @return the outcome
     * @throws NullPointerException if an argument is {@code null}
     */
    public static Conversion of(ValueType<?> type, String text) {
        // Outside the try, which would turn a missing argument into a refused word.
        Objects.requireNonNull(type, "type");
        Objects.requireNonNull(text, "text");
        try {
            return new Conversion(type.read(text), "");
        } catch (InterruptedException failure) {
            Thread.currentThread().interrupt();
            return new Conversion(null, failure.getClass().getName());
        } catch (Exception failure) {
            return new Conversion(null, failure.getClass().getName());
        }
    }

    /**
     * Returns what a value type accepts, for the text of a refusal.
     *
     * <p>A runtime exception of the type gives the empty text, because its message may hold what
     * was typed.
     *
     * @param type the type that refused a word
     * @return {@code one of} and the words of a fixed set, else the label; may be empty
     */
    public static String expectedOf(ValueType<?> type) {
        try {
            List<String> words = type.words();
            if (words != null && !words.isEmpty()) {
                return "one of " + String.join(", ", words);
            }
            return Objects.toString(type.label(), "");
        } catch (RuntimeException failure) {
            return "";
        }
    }

    /**
     * Tells whether the word gave a value.
     *
     * @return {@code false} when the word was refused
     */
    public boolean isAccepted() {
        return value != null;
    }

    /**
     * Returns the value read from the word.
     *
     * @return the value; {@code null} when the word was refused
     */
    public Object value() {
        return value;
    }

    /**
     * Returns the class name of the exception that refused the word.
     *
     * @return the class name; empty when the word was accepted or the type returned {@code null}
     */
    public String causeType() {
        return causeType;
    }
}
