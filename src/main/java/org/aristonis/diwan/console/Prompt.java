// --- about start ---
// desc: The questions a command can ask the person who runs it.
// outline: Prompt, text, secret, confirm, choose, chooseMany, value
// --- about end ---
package org.aristonis.diwan.console;

import java.util.List;
import java.util.Objects;
import java.util.function.Function;
import org.aristonis.diwan.console.input.ValueType;
import org.aristonis.diwan.console.internal.ask.Asker;

/**
 * Asks the person who runs a command; {@link CommandRun#ask()} gives it.
 *
 * <p>Somebody can answer only when the run was started at a terminal whose input is interactive,
 * without {@code -n} or {@code --no-interaction}, not quiet and not silent. When the input ends,
 * nothing more is asked in that run and in the commands it calls.
 *
 * <p>An answer is taken as typed, never trimmed. A refused answer is asked again, up to the
 * number of tries of the kernel. A question and a label are shown as data, never as a format,
 * with control characters and the characters that override the direction of text removed. Both
 * writers of the run are flushed before a question.
 *
 * <p>No error holds a typed text. What the terminal, or a function or type given here, throws
 * passes unchanged.
 *
 * <p>Thread safety: as that of the run it comes from.
 */
public final class Prompt {

    private final Asker asker;

    Prompt(Asker asker) {
        this.asker = asker;
    }

    /**
     * Asks for a line of text.
     *
     * <p>An empty answer gives the empty text. An answer with a character that was lost in
     * reading ({@code U+FFFD}) is wrong and asked again.
     *
     * @param question the question
     * @return the text as typed
     * @throws NullPointerException if {@code question} is {@code null}
     * @throws org.aristonis.diwan.console.exception.DiwanConsoleNoAnswerException with reason
     *     {@code NOBODY} when nobody can answer, {@code END_OF_INPUT} when the input has ended,
     *     {@code INTERRUPTED} when the question is interrupted or a stop is requested, and
     *     {@code TRIES_USED} when every try was wrong
     */
    public String text(String question) {
        return asker.text(question, null);
    }

    /**
     * Asks for a line of text and shows a default.
     *
     * <p>An empty answer gives the default, and so does a question that nobody can answer or
     * whose input has ended. An answer with a lost character ({@code U+FFFD}) is wrong and asked
     * again. The default is returned as given, while the text on the screen is cleaned.
     *
     * @param question the question
     * @param defaultValue the default
     * @return the text as typed, or the default
     * @throws NullPointerException if an argument is {@code null}
     * @throws org.aristonis.diwan.console.exception.DiwanConsoleNoAnswerException with reason
     *     {@code INTERRUPTED} when the question is interrupted or a stop is requested, also
     *     though there is a default, and {@code TRIES_USED} when every try was wrong
     */
    public String text(String question, String defaultValue) {
        return asker.text(question, Objects.requireNonNull(defaultValue, "defaultValue"));
    }

    /**
     * Asks for a text that is not shown while it is typed.
     *
     * <p>An empty answer gives an empty array. An answer with a lost character
     * ({@code U+FFFD}) is wrong and asked again. There is never a fallback to a read that shows
     * the text.
     *
     * @param question the question
     * @return the typed characters; the caller clears the array after use
     * @throws NullPointerException if {@code question} is {@code null}
     * @throws org.aristonis.diwan.console.exception.DiwanConsoleNoAnswerException with reason
     *     {@code NOBODY} when nobody can answer, {@code END_OF_INPUT} when the input has ended,
     *     {@code INTERRUPTED} when the question is interrupted or a stop is requested, and
     *     {@code TRIES_USED} when every try was wrong
     */
    public char[] secret(String question) {
        return asker.secret(question);
    }

    /**
     * Asks a yes or no question.
     *
     * <p>Only {@code y}, {@code yes}, {@code n} and {@code no} are accepted, in any ASCII case;
     * anything else is wrong and asked again. An empty answer gives the default, and so does a
     * question that nobody can answer or whose input has ended.
     *
     * @param question the question
     * @param defaultValue the default
     * @return {@code true} for yes
     * @throws NullPointerException if {@code question} is {@code null}
     * @throws org.aristonis.diwan.console.exception.DiwanConsoleNoAnswerException with reason
     *     {@code INTERRUPTED} when the question is interrupted or a stop is requested, also
     *     though there is a default, and {@code TRIES_USED} when every try was wrong
     */
    public boolean confirm(String question, boolean defaultValue) {
        return asker.confirm(question, defaultValue);
    }

    /**
     * Asks for one of several choices, listed with numbers from 1. The answer is the label of a
     * choice or, when no label matches, its number.
     *
     * <p>Any other answer, an empty one included, is wrong and asked again.
     *
     * @param <T> the type of a choice
     * @param question the question
     * @param choices the choices, copied before they are used
     * @param label gives the text of a choice
     * @return the chosen one
     * @throws NullPointerException if an argument, a choice or a label is {@code null}
     * @throws org.aristonis.diwan.console.exception.DiwanConsoleBadDefinitionException before
     *     anything is shown, with reason {@code BAD_CHOICE_LIST} when there is no choice, or a
     *     label is blank, has several lines or is used twice
     * @throws org.aristonis.diwan.console.exception.DiwanConsoleNoAnswerException with reason
     *     {@code NOBODY} when nobody can answer, {@code END_OF_INPUT} when the input has ended,
     *     {@code INTERRUPTED} when the question is interrupted or a stop is requested, and
     *     {@code TRIES_USED} when every try was wrong
     */
    public <T> T choose(String question, List<T> choices, Function<? super T, String> label) {
        return asker.choose(question, choices, label);
    }

    /**
     * Asks for one of several choices and shows a default. The answer is the label of a choice
     * or, when no label matches, its number from 1.
     *
     * <p>An empty answer gives the default, and so does a question that nobody can answer or
     * whose input has ended. Any other answer that names no choice is wrong and asked again.
     *
     * @param <T> the type of a choice
     * @param question the question
     * @param choices the choices, copied before they are used
     * @param label gives the text of a choice
     * @param defaultValue one of the choices, by {@code equals}
     * @return the chosen one
     * @throws NullPointerException if an argument, a choice or a label is {@code null}
     * @throws org.aristonis.diwan.console.exception.DiwanConsoleBadDefinitionException before
     *     anything is shown, with reason {@code BAD_CHOICE_LIST} when there is no choice, or a
     *     label is blank, has several lines or is used twice, and {@code DEFAULT_NOT_OFFERED}
     *     when the default is not among the choices
     * @throws org.aristonis.diwan.console.exception.DiwanConsoleNoAnswerException with reason
     *     {@code INTERRUPTED} when the question is interrupted or a stop is requested, also
     *     though there is a default, and {@code TRIES_USED} when every try was wrong
     */
    public <T> T choose(String question, List<T> choices, Function<? super T, String> label,
            T defaultValue) {
        return asker.choose(question, choices, label, defaultValue);
    }

    /**
     * Asks for one or several choices, typed with commas between them and no spaces around the
     * commas. Each is the label of a choice or its number from 1.
     *
     * <p>There is no default: an empty answer, and one with a part that names no choice, is
     * wrong and asked again.
     *
     * @param <T> the type of a choice
     * @param question the question
     * @param choices the choices, copied before they are used
     * @param label gives the text of a choice
     * @return the chosen ones in the typed order, each once; an unmodifiable list
     * @throws NullPointerException if an argument, a choice or a label is {@code null}
     * @throws org.aristonis.diwan.console.exception.DiwanConsoleBadDefinitionException before
     *     anything is shown, with reason {@code BAD_CHOICE_LIST} when there is no choice, or a
     *     label is blank, has several lines, holds a comma or is used twice
     * @throws org.aristonis.diwan.console.exception.DiwanConsoleNoAnswerException with reason
     *     {@code NOBODY} when nobody can answer, {@code END_OF_INPUT} when the input has ended,
     *     {@code INTERRUPTED} when the question is interrupted or a stop is requested, and
     *     {@code TRIES_USED} when every try was wrong
     */
    public <T> List<T> chooseMany(String question, List<T> choices,
            Function<? super T, String> label) {
        return asker.chooseMany(question, choices, label);
    }

    /**
     * Asks for a value of a type.
     *
     * <p>An empty answer is given to the type, which accepts or refuses it. An answer the type
     * refuses, or one with a lost character ({@code U+FFFD}), is wrong and asked again.
     *
     * @param <T> the type of the value
     * @param question the question
     * @param type the type that reads the answer
     * @return the value
     * @throws NullPointerException if an argument is {@code null}
     * @throws org.aristonis.diwan.console.exception.DiwanConsoleNoAnswerException with reason
     *     {@code NOBODY} when nobody can answer, {@code END_OF_INPUT} when the input has ended,
     *     {@code INTERRUPTED} when the question is interrupted or a stop is requested, and
     *     {@code TRIES_USED} when every try was wrong
     */
    public <T> T value(String question, ValueType<T> type) {
        return asker.value(question, type);
    }
}
