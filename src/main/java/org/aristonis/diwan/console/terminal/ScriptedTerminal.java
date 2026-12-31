// --- about start ---
// desc: A terminal for tests: prepared answers in order, then the end of the input; records the
//   questions and the written text.
// outline: ScriptedTerminal, output, errors, isColorOutput, isColorErrors, isInteractive,
//   readLine, readHidden, questions, outputText, errorText
// --- about end ---
package org.aristonis.diwan.console.terminal;

import java.io.PrintWriter;
import java.io.StringWriter;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Deque;
import java.util.List;
import java.util.Objects;

/**
 * A {@link Terminal} for tests, made by {@link Terminal#scripted(String...)}.
 *
 * <p>Plain and hidden reads take the prepared answers from one queue, in order. After the last one
 * every read gives the end of the input. It records the questions and the written text, never an
 * answer. It is interactive and takes no colour. Two threads can use it.
 */
public final class ScriptedTerminal implements Terminal {

    // Not the monitor of this object: the console holds that one while a question is open, and
    // other threads must still get through.
    private final Object lock = new Object();
    private final Deque<String> answers = new ArrayDeque<>();
    private final List<String> questions = new ArrayList<>();
    private final StringWriter outputBuffer = new StringWriter();
    private final StringWriter errorBuffer = new StringWriter();
    private final PrintWriter output = new PrintWriter(outputBuffer);
    private final PrintWriter errors = new PrintWriter(errorBuffer);

    ScriptedTerminal(String... answers) {
        for (String answer : Objects.requireNonNull(answers, "answers")) {
            this.answers.add(Objects.requireNonNull(answer, "answer"));
        }
    }

    /**
     * {@inheritDoc}
     *
     * @return the writer whose text {@link #outputText()} gives
     */
    @Override
    public PrintWriter output() {
        return output;
    }

    /**
     * {@inheritDoc}
     *
     * @return the writer whose text {@link #errorText()} gives
     */
    @Override
    public PrintWriter errors() {
        return errors;
    }

    /**
     * {@inheritDoc}
     *
     * @return {@code false}
     */
    @Override
    public boolean isColorOutput() {
        return false;
    }

    /**
     * {@inheritDoc}
     *
     * @return {@code false}
     */
    @Override
    public boolean isColorErrors() {
        return false;
    }

    /**
     * {@inheritDoc}
     *
     * @return {@code true}
     */
    @Override
    public boolean isInteractive() {
        return true;
    }

    /**
     * Records the prompt and gives the next prepared answer.
     *
     * @param prompt the text of the question
     * @return the next answer, or the end of the input when none is left
     * @throws NullPointerException if {@code prompt} is {@code null}
     */
    @Override
    public Reply<String> readLine(String prompt) {
        String answer = next(prompt);
        return answer == null ? Reply.<String>end() : Reply.answer(answer);
    }

    /**
     * Records the prompt and gives the next prepared answer as a new array.
     *
     * @param prompt the text of the question
     * @return the next answer, or the end of the input when none is left
     * @throws NullPointerException if {@code prompt} is {@code null}
     */
    @Override
    public Reply<char[]> readHidden(String prompt) {
        String answer = next(prompt);
        return answer == null ? Reply.<char[]>end() : Reply.answer(answer.toCharArray());
    }

    /**
     * Returns the prompts of the reads so far, plain and hidden, in order. The layout of a prompt
     * can change between versions, so a test looks for its own question in it.
     *
     * @return a copy that cannot be changed
     */
    public List<String> questions() {
        synchronized (lock) {
            return Collections.unmodifiableList(new ArrayList<>(questions));
        }
    }

    /**
     * Returns what was written to {@link #output()} so far. The prompts are not part of it.
     *
     * @return the written text
     */
    public String outputText() {
        return outputBuffer.toString();
    }

    /**
     * Returns what was written to {@link #errors()} so far.
     *
     * @return the written text
     */
    public String errorText() {
        return errorBuffer.toString();
    }

    // Null when no answer is left.
    private String next(String prompt) {
        Objects.requireNonNull(prompt, "prompt");
        synchronized (lock) {
            questions.add(prompt);
            return answers.poll();
        }
    }
}
