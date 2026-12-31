// --- about start ---
// desc: The value types an input can have: text, whole numbers, decimals, an enum choice and a
//   client's own type.
// outline: Values, text, integer, longNumber, decimal, choice, of, isOffered, wordOf, Type
// --- about end ---
package org.aristonis.diwan.console.input;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import org.aristonis.diwan.console.exception.BadDefinitionReason;
import org.aristonis.diwan.console.exception.DiwanConsoleBadDefinitionException;
import org.aristonis.diwan.console.internal.text.Names;

/**
 * Makes the {@link ValueType} of an input.
 *
 * <p>Every type made here is immutable and safe to share across threads; a type made by
 * {@link #of} is as safe as its reader. Numbers are written in ASCII digits with an optional
 * leading minus, so they are read the same under every default locale.
 */
public final class Values {

    /** The most characters a decimal may have when no limit is given. */
    public static final int DEFAULT_MAX_DECIMAL_LENGTH = 1000;

    private static final String TEXT_LABEL = "text";
    private static final String WHOLE_LABEL = "integer";
    private static final String CHOICE = "choice";

    private Values() {
    }

    /**
     * Returns the type that keeps the typed word as it is, the empty text included.
     *
     * @return the type, with the label {@code text}
     */
    public static ValueType<String> text() {
        return new Type<String>(TEXT_LABEL, text -> Objects.requireNonNull(text, TEXT_LABEL));
    }

    /**
     * Returns the type of a whole number in the range of an {@code int}.
     *
     * <p>It reads an optional minus and ASCII digits, and throws {@link NumberFormatException}
     * for anything else.
     *
     * @return the type, with the label {@code integer}
     */
    public static ValueType<Integer> integer() {
        return new Type<Integer>(WHOLE_LABEL, NumberText::toInt);
    }

    /**
     * Returns the type of a whole number in the range of a {@code long}.
     *
     * <p>It reads an optional minus and ASCII digits, and throws {@link NumberFormatException}
     * for anything else.
     *
     * @return the type, with the label {@code integer}
     */
    public static ValueType<Long> longNumber() {
        return new Type<Long>(WHOLE_LABEL, NumberText::toLong);
    }

    /**
     * Returns the decimal type limited to {@link #DEFAULT_MAX_DECIMAL_LENGTH} characters.
     *
     * @return the type, as {@link #decimal(int)} makes it
     */
    public static ValueType<BigDecimal> decimal() {
        return decimal(DEFAULT_MAX_DECIMAL_LENGTH);
    }

    /**
     * Returns the type of a decimal of limited length.
     *
     * <p>It reads an optional minus, ASCII digits and at most one point with digits on both
     * sides, and keeps the scale as typed. It throws {@link NumberFormatException} for anything
     * else and for a longer text.
     *
     * @param maxLength the most characters the typed word may have, minus and point included
     * @return the type, with a label that names the limit
     * @throws IllegalArgumentException if {@code maxLength} is below 1
     */
    public static ValueType<BigDecimal> decimal(int maxLength) {
        if (maxLength < 1) {
            throw new IllegalArgumentException("maxLength must be at least 1: " + maxLength);
        }
        return new Type<BigDecimal>(
                "decimal of at most " + maxLength + " characters",
                text -> NumberText.toDecimal(text, maxLength));
    }

    /**
     * Returns the type that accepts one of the given constants.
     *
     * <p>The word of a constant is its {@link Enum#name() name} in lower case with dashes for
     * underscores, the same under every default locale: {@code DARK_BLUE} is typed as
     * {@code dark-blue}. A word is matched exactly; any other text is refused with an
     * {@link IllegalArgumentException}. {@link ValueType#words()} returns the words in the order
     * given here. The array is copied.
     *
     * @param <E> the enum type
     * @param constants the accepted constants, in the order to show them
     * @return the type, with the label {@code choice}
     * @throws DiwanConsoleBadDefinitionException if there is no constant, a constant is
     *     {@code null}, a word does not have the form of an input name, or two words are equal
     * @throws NullPointerException if the array is {@code null}
     */
    @SafeVarargs
    public static <E extends Enum<E>> ValueType<E> choice(E... constants) {
        // Copied element by element: javac reports clone() of a generic varargs array as heap
        // pollution. Only the copy is checked and read.
        List<E> copy = new ArrayList<>();
        for (E constant : constants) {
            copy.add(constant);
        }
        if (copy.isEmpty()) {
            throw badChoice(copy);
        }
        Map<String, E> byWord = new LinkedHashMap<>();
        for (E constant : copy) {
            if (constant == null) {
                throw badChoice(copy);
            }
            String word = wordOf(constant);
            if (!Names.isInputName(word) || byWord.put(word, constant) != null) {
                throw badChoice(copy);
            }
        }
        return new Type<E>(
                CHOICE,
                text -> {
                    E constant = byWord.get(text);
                    if (constant == null) {
                        throw new IllegalArgumentException("not one of the allowed words");
                    }
                    return constant;
                },
                new ArrayList<>(byWord.keySet()),
                copy);
    }

    /**
     * Returns a type of the caller's own.
     *
     * <p>What the reader returns or throws is passed on unchanged, {@code null} included. The
     * reader follows the rules of {@link ValueType}: it keeps no state and does no slow or
     * outside work.
     *
     * @param <T> the type of the value
     * @param label the short name of what is accepted, shown to the user
     * @param reader the function that reads one typed word
     * @return the type; it lists no words
     * @throws IllegalArgumentException if {@code label} is empty or blank
     * @throws NullPointerException if an argument is {@code null}
     */
    public static <T> ValueType<T> of(String label, ValueType.Reader<? extends T> reader) {
        Objects.requireNonNull(label, "label");
        Objects.requireNonNull(reader, "reader");
        if (label.chars().allMatch(Character::isWhitespace)) {
            throw new IllegalArgumentException("label must not be blank");
        }
        return new Type<T>(label, reader);
    }

    // Only a type made by choice is compared. Asking a client type would run its code while the
    // input is made.
    static boolean isOffered(ValueType<?> type, Object value) {
        if (!(type instanceof Type<?> made) || made.constants == null) {
            return true;
        }
        return made.constants.contains(value);
    }

    private static String wordOf(Enum<?> constant) {
        // name() is final, unlike toString(); ROOT keeps I from becoming a dotless i.
        return constant.name().toLowerCase(Locale.ROOT).replace('_', '-');
    }

    private static DiwanConsoleBadDefinitionException badChoice(List<? extends Enum<?>> constants) {
        String name = "";
        for (Enum<?> constant : constants) {
            if (constant != null) {
                name = constant.getDeclaringClass().getSimpleName();
                break;
            }
        }
        return new DiwanConsoleBadDefinitionException(name, BadDefinitionReason.BAD_CHOICE);
    }

    private static final class Type<T> implements ValueType<T> {

        private final String label;
        private final ValueType.Reader<? extends T> reader;
        private final List<String> words;
        // Null unless the type is a choice.
        private final List<?> constants;

        Type(String label, ValueType.Reader<? extends T> reader) {
            this(label, reader, new ArrayList<>(), null);
        }

        Type(String label, ValueType.Reader<? extends T> reader, List<String> words,
                List<?> constants) {
            this.label = label;
            this.reader = reader;
            this.words = Collections.unmodifiableList(words);
            this.constants = constants;
        }

        @Override
        public String label() {
            return label;
        }

        @Override
        public T read(String text) throws Exception {
            return reader.read(text);
        }

        @Override
        public List<String> words() {
            return words;
        }
    }
}
