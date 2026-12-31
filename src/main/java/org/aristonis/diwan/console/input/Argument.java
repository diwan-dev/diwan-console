// --- about start ---
// desc: An input typed by its place among the words: required, with a default, optional or a list;
//   a required one can carry a question.
// outline: Argument, required, value, optional, list, description, askWhenMissing,
//   missingQuestion
// --- about end ---
package org.aristonis.diwan.console.input;

import java.util.List;
import java.util.Objects;
import java.util.Optional;
import org.aristonis.diwan.console.exception.BadDefinitionReason;
import org.aristonis.diwan.console.exception.DiwanConsoleBadDefinitionException;

/**
 * An input that the user types by its place among the words, without a name in front.
 *
 * <p>A name starts with a lower-case ASCII letter and holds lower-case ASCII letters and digits in
 * parts joined by one dash. No name is reserved for an argument.
 *
 * <pre>{@code
 * Argument<Integer> days = Argument.value("days", Values.integer(), 30)
 *         .description("How many days to keep");
 * Argument<List<String>> files = Argument.list("files", Values.text());
 * }</pre>
 *
 * @param <T> the type of what is read for this argument
 */
public final class Argument<T> extends Input<T> {

    // Null when the argument has no question.
    private final String question;

    private Argument(String name, ValueType<?> type, boolean required, boolean list,
            Object defaultValue) {
        super(name, type, required, list, defaultValue);
        this.question = null;
    }

    private Argument(Argument<T> source, String description, String question) {
        super(source, description);
        this.question = question;
    }

    /**
     * Makes an argument that the user has to type.
     *
     * @param <T> the type of the value
     * @param name the name of the argument
     * @param type the type that reads the typed word
     * @return the argument
     * @throws DiwanConsoleBadDefinitionException if {@code name} does not have the allowed form
     * @throws NullPointerException if an argument is {@code null}
     */
    public static <T> Argument<T> required(String name, ValueType<T> type) {
        requireNameForm(name, type);
        return new Argument<T>(name, type, true, false, null);
    }

    /**
     * Makes an argument that has a default for when the user types nothing.
     *
     * <p>The default is fixed when the input is made. It is one object for every run and every
     * thread, so it must be immutable. Help shows it, so it is never a secret. For a type made by
     * {@link Values#choice} it has to be one of the offered constants. For any other type it may
     * be a value the user could not type; the type is not asked about it.
     *
     * @param <T> the type of the value
     * @param name the name of the argument
     * @param type the type that reads the typed word
     * @param defaultValue the value when nothing is typed
     * @return the argument
     * @throws DiwanConsoleBadDefinitionException if {@code name} does not have the allowed form
     *     or {@code defaultValue} is {@code null} or is not one of the constants of a choice
     * @throws NullPointerException if {@code name} or {@code type} is {@code null}
     */
    public static <T> Argument<T> value(String name, ValueType<T> type, T defaultValue) {
        requireNameForm(name, type);
        requireDefault(name, type, defaultValue);
        return new Argument<T>(name, type, false, false, defaultValue);
    }

    /**
     * Makes an argument that may be left out; what is read is then empty.
     *
     * @param <T> the type of the value
     * @param name the name of the argument
     * @param type the type that reads the typed word
     * @return the argument
     * @throws DiwanConsoleBadDefinitionException if {@code name} does not have the allowed form
     * @throws NullPointerException if an argument is {@code null}
     */
    public static <T> Argument<Optional<T>> optional(String name, ValueType<T> type) {
        requireNameForm(name, type);
        return new Argument<Optional<T>>(name, type, false, false, null);
    }

    /**
     * Makes an argument that takes any number of words, none included.
     *
     * @param <T> the type of one element
     * @param name the name of the argument
     * @param type the type that reads each typed word
     * @return the argument
     * @throws DiwanConsoleBadDefinitionException if {@code name} does not have the allowed form
     * @throws NullPointerException if an argument is {@code null}
     */
    public static <T> Argument<List<T>> list(String name, ValueType<T> type) {
        requireNameForm(name, type);
        return new Argument<List<T>>(name, type, false, true, null);
    }

    /**
     * Returns a copy of this argument with the given description.
     *
     * @param text the description; it replaces the one of this argument
     * @return the copy, equal to this argument
     * @throws NullPointerException if {@code text} is {@code null}
     */
    @Override
    public Argument<T> description(String text) {
        return new Argument<T>(this, text, question);
    }

    /**
     * Returns a copy of this argument with a question to ask when the user typed no value.
     *
     * <p>The question is asked only when somebody can answer it and every other missing
     * argument has a question too; otherwise the run fails as for any missing argument.
     *
     * @param question the question; it replaces the one of this argument
     * @return the copy, equal to this argument
     * @throws DiwanConsoleBadDefinitionException if this argument is not required, as every
     *     argument not made with {@link #required} is
     * @throws IllegalArgumentException if {@code question} is empty or blank
     * @throws NullPointerException if {@code question} is {@code null}
     */
    public Argument<T> askWhenMissing(String question) {
        Objects.requireNonNull(question, "question");
        if (!isRequired()) {
            throw new DiwanConsoleBadDefinitionException(
                    name(), BadDefinitionReason.QUESTION_NOT_ALLOWED);
        }
        if (question.chars().allMatch(Character::isWhitespace)) {
            throw new IllegalArgumentException("question must not be blank");
        }
        return new Argument<T>(this, description(), question);
    }

    /**
     * Returns the question to ask when the user typed no value.
     *
     * @return the question; empty when none was given
     */
    public Optional<String> missingQuestion() {
        return Optional.ofNullable(question);
    }

    @Override
    String kind() {
        return "argument";
    }
}
