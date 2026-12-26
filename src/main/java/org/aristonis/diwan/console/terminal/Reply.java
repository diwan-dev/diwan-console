// --- about start ---
// desc: What one read of a terminal gave: an answer, the end of the input or an interruption.
// outline: Reply, answer, end, interrupted, isAnswer, isEnd, isInterrupted, value
// --- about end ---
package org.aristonis.diwan.console.terminal;

import java.util.Objects;

/**
 * What one read of a {@link Terminal} gave: an answer, the end of the input or an interruption.
 *
 * <p>The object never changes, but it holds the value of an answer itself and not a copy, so
 * clearing an array clears the value of the reply.
 *
 * @param <T> the type of an answer
 */
public final class Reply<T> {

    private enum State {
        ANSWER("answer"),
        END("end"),
        INTERRUPTED("interrupted");

        private final String word;

        State(String word) {
            this.word = word;
        }
    }

    private final State state;
    private final T value;

    private Reply(State state, T value) {
        this.state = state;
        this.value = value;
    }

    /**
     * Returns a reply that holds an answer.
     *
     * @param <T> the type of the answer
     * @param value what was read
     * @return the reply
     * @throws NullPointerException if {@code value} is {@code null}
     */
    public static <T> Reply<T> answer(T value) {
        return new Reply<T>(State.ANSWER, Objects.requireNonNull(value, "value"));
    }

    /**
     * Returns the reply of a read that found the input ended.
     *
     * @param <T> the type an answer would have had
     * @return the reply
     */
    public static <T> Reply<T> end() {
        return new Reply<T>(State.END, null);
    }

    /**
     * Returns the reply of a read that the person broke off, as with Ctrl+C. It asks the run to
     * stop.
     *
     * @param <T> the type an answer would have had
     * @return the reply
     */
    public static <T> Reply<T> interrupted() {
        return new Reply<T>(State.INTERRUPTED, null);
    }

    /**
     * Tells whether this reply holds an answer.
     *
     * @return {@code true} for an answer
     */
    public boolean isAnswer() {
        return state == State.ANSWER;
    }

    /**
     * Tells whether the input has ended.
     *
     * @return {@code true} for the end of the input
     */
    public boolean isEnd() {
        return state == State.END;
    }

    /**
     * Tells whether the read was broken off.
     *
     * @return {@code true} for an interruption
     */
    public boolean isInterrupted() {
        return state == State.INTERRUPTED;
    }

    /**
     * Returns the answer.
     *
     * @return the object given to {@link #answer}
     * @throws IllegalStateException if this reply is no answer
     */
    public T value() {
        if (state != State.ANSWER) {
            throw new IllegalStateException("a reply without an answer has no value");
        }
        return value;
    }

    /**
     * Returns the state of this reply. The value is left out because it can be a secret.
     *
     * @return the state, without the value
     */
    @Override
    public String toString() {
        return "Reply[" + state.word + "]";
    }
}
