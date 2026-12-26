// --- about start ---
// desc: The kinds of question of one run: the prompt, what is accepted and the default of each;
//   also answers a missing argument; not exported.
// outline: Asker, text, secret, confirm, choose, chooseMany, value, answer
// --- about end ---
package org.aristonis.diwan.console.internal.ask;

import java.io.PrintWriter;
import java.util.List;
import java.util.Objects;
import java.util.function.Function;
import java.util.function.Supplier;
import org.aristonis.diwan.console.input.Argument;
import org.aristonis.diwan.console.input.ValueType;
import org.aristonis.diwan.console.internal.ask.AskLoop.Question;
import org.aristonis.diwan.console.internal.ask.AskLoop.Reading;
import org.aristonis.diwan.console.internal.stop.RunStop;
import org.aristonis.diwan.console.internal.text.Cleaning;
import org.aristonis.diwan.console.internal.token.Answers;
import org.aristonis.diwan.console.internal.token.Conversion;

/**
 * Asks the questions of one run.
 *
 * <p>Every question behaves the same way. A requested stop or an interrupted read is an error,
 * never the default. When nobody can answer or the input has ended, the default is returned
 * without a question, and without a default it is an error. A refused answer is asked again up to
 * the tries of the dialog. No error holds a typed text.
 *
 * <p>Besides what each method names, it throws {@link
 * org.aristonis.diwan.console.exception.DiwanConsoleNoAnswerException} with the reason for no
 * answer, and lets through what the terminal or a function of the caller throws.
 */
public final class Asker implements Answers {

    private static final String RETRY = "Not a valid answer.\n";

    private final String command;
    private final AskLoop loop;

    /**
     * Creates the asker of one run.
     *
     * @param command the name of the command that asks
     * @param dialog the terminal, the tries and the end of the input
     * @param quiet whether the run is quiet, so that nobody is asked
     * @param stop the stop of the outermost run
     * @param output the normal output of the run, flushed before a question
     * @param errors the error output of the run, flushed before a question
     * @throws NullPointerException if an argument is {@code null}
     */
    public Asker(String command, Dialog dialog, boolean quiet, RunStop stop, PrintWriter output,
            PrintWriter errors) {
        this.command = Objects.requireNonNull(command, "command");
        this.loop = new AskLoop(command, dialog, quiet, stop, output, errors);
    }

    /**
     * Asks for a line of text, kept as typed.
     *
     * @param question the question
     * @param fallbackOrNull the default, shown and taken for an empty answer; {@code null} for
     *     none, and then an empty answer is the empty text
     * @return the text
     * @throws NullPointerException if {@code question} is {@code null}
     */
    public String text(String question, String fallbackOrNull) {
        String prompt = shown(question)
                + (fallbackOrNull == null ? "" : " [" + shown(fallbackOrNull) + "]") + " ";
        return loop.ask(Question.required(
                Reading.PLAIN, prompt, Function.<String>identity(), fallbackOrNull, plain()));
    }

    /**
     * Asks for a text that is not shown while it is typed.
     *
     * @param question the question
     * @return the typed characters, possibly none; the caller clears the array
     * @throws NullPointerException if {@code question} is {@code null}
     */
    public char[] secret(String question) {
        return loop.ask(Question.required(Reading.HIDDEN, shown(question) + " ",
                Function.<char[]>identity(), null, plain()));
    }

    /**
     * Asks a yes or no question. It accepts {@code y}, {@code yes}, {@code n} and {@code no} in
     * any ASCII case.
     *
     * @param question the question
     * @param defaultValue the answer for an empty line or when nobody can answer
     * @return {@code true} for yes
     * @throws NullPointerException if {@code question} is {@code null}
     */
    public boolean confirm(String question, boolean defaultValue) {
        String prompt = shown(question) + " (yes/no) [" + (defaultValue ? "yes" : "no") + "]: ";
        return loop.ask(Question.required(
                Reading.PLAIN, prompt, Asker::yesOrNo, defaultValue, plain()));
    }

    /**
     * Asks for one of several choices, typed as its label or its number from 1.
     *
     * @param <T> the type of a choice
     * @param question the question
     * @param choices the choices, copied before they are used
     * @param label gives the text of a choice
     * @return the chosen one
     * @throws org.aristonis.diwan.console.exception.DiwanConsoleBadDefinitionException if there
     *     is no choice, or a label is blank, has several lines or is used twice
     * @throws NullPointerException if an argument, a choice or a label is {@code null}
     */
    public <T> T choose(String question, List<T> choices, Function<? super T, String> label) {
        String asked = shown(question);
        Choices<T> offered = Choices.of(command, choices, label, false);
        return loop.ask(Question.required(
                Reading.PLAIN, asked + offered.menu(), offered::one, null, plain()));
    }

    /**
     * Asks for one of several choices and takes a default for an empty line.
     *
     * @param <T> the type of a choice
     * @param question the question
     * @param choices the choices, copied before they are used
     * @param label gives the text of a choice
     * @param defaultValue one of the choices, by {@code equals}
     * @return the chosen one
     * @throws org.aristonis.diwan.console.exception.DiwanConsoleBadDefinitionException if the
     *     choices are wrong as for the form without a default, or {@code defaultValue} is not one
     *     of them
     * @throws NullPointerException if an argument, a choice or a label is {@code null}
     */
    public <T> T choose(String question, List<T> choices, Function<? super T, String> label,
            T defaultValue) {
        String asked = shown(question);
        Choices<T> offered = Choices.of(command, choices, label, false);
        int index = offered.offered(defaultValue);
        String prompt = asked + " [" + offered.labelAt(index) + "]" + offered.menu();
        return loop.ask(Question.required(
                Reading.PLAIN, prompt, offered::one, offered.at(index), plain()));
    }

    /**
     * Asks for one or several choices, split at commas.
     *
     * @param <T> the type of a choice
     * @param question the question
     * @param choices the choices, copied before they are used
     * @param label gives the text of a choice
     * @return the chosen ones in the typed order, each once; an unmodifiable list
     * @throws org.aristonis.diwan.console.exception.DiwanConsoleBadDefinitionException if there
     *     is no choice, or a label is blank, has several lines, holds a comma or is used twice
     * @throws NullPointerException if an argument, a choice or a label is {@code null}
     */
    public <T> List<T> chooseMany(String question, List<T> choices,
            Function<? super T, String> label) {
        String asked = shown(question);
        Choices<T> offered = Choices.of(command, choices, label, true);
        String prompt = asked + " (separate with commas)" + offered.menu();
        return loop.ask(Question.required(Reading.PLAIN, prompt, offered::many, null, plain()));
    }

    /**
     * Asks for a value of a type. An empty answer is given to the type.
     *
     * @param <T> the type of the value
     * @param question the question
     * @param type the type that reads the answer
     * @return the value
     * @throws NullPointerException if an argument is {@code null}
     */
    public <T> T value(String question, ValueType<T> type) {
        Objects.requireNonNull(type, "type");
        return loop.ask(Question.required(Reading.PLAIN, shown(question) + " ",
                text -> read(type, text), null, expecting(type)));
    }

    /**
     * Asks the question of a missing argument. An empty answer is refused.
     *
     * @param argument the missing argument
     * @return the value; {@code null} when nobody can answer or the input has ended
     * @throws IllegalArgumentException if the argument has no question
     * @throws NullPointerException if {@code argument} is {@code null}
     */
    @Override
    public Object answer(Argument<?> argument) {
        String question = argument.missingQuestion().orElse(null);
        if (question == null) {
            throw new IllegalArgumentException("argument " + argument.name() + " has no question");
        }
        ValueType<?> type = argument.type();
        // Named type arguments, so that the captured type of the argument does not take part.
        return loop.ask(Question.<String, Object>skippable(Reading.PLAIN, shown(question) + " ",
                text -> text.isEmpty() ? null : read(type, text), expecting(type)));
    }

    // Data in a question must not be able to rewrite the screen.
    private static String shown(String text) {
        return String.join("\n", Cleaning.lines(Objects.requireNonNull(text, "question")));
    }

    private static Supplier<String> plain() {
        return () -> RETRY;
    }

    private static Supplier<String> expecting(ValueType<?> type) {
        return () -> {
            String expected = shown(Conversion.expectedOf(type));
            return expected.isEmpty()
                    ? RETRY
                    : "Not a valid answer, expected: " + expected + ".\n";
        };
    }

    // Null when the type refuses the text.
    @SuppressWarnings("unchecked")
    private static <T> T read(ValueType<T> type, String text) {
        return (T) Conversion.of(type, text).value();
    }

    // An own fold: equalsIgnoreCase also matches letters outside ASCII, such as U+017F for s.
    private static Boolean yesOrNo(String answer) {
        StringBuilder folded = new StringBuilder(answer.length());
        for (int i = 0; i < answer.length(); i++) {
            char c = answer.charAt(i);
            folded.append(c >= 'A' && c <= 'Z' ? (char) (c - 'A' + 'a') : c);
        }
        String word = folded.toString();
        if (word.equals("y") || word.equals("yes")) {
            return Boolean.TRUE;
        }
        return word.equals("n") || word.equals("no") ? Boolean.FALSE : null;
    }
}
