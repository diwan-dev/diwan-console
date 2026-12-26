// --- about start ---
// desc: The one loop that asks: stop, nobody to answer, end of the input, interruption, tries,
//   default and the clearing of refused hidden answers; not exported.
// outline: AskLoop, ask, askAt, read, accept, unanswered, Question, Reading
// --- about end ---
package org.aristonis.diwan.console.internal.ask;

import java.io.PrintWriter;
import java.util.Arrays;
import java.util.Objects;
import java.util.function.Function;
import java.util.function.Supplier;
import org.aristonis.diwan.console.exception.DiwanConsoleNoAnswerException;
import org.aristonis.diwan.console.exception.NoAnswerReason;
import org.aristonis.diwan.console.internal.stop.RunStop;
import org.aristonis.diwan.console.terminal.Reply;
import org.aristonis.diwan.console.terminal.Terminal;

/**
 * Asks one question of one run. The order of its steps decides that a stop or an interruption
 * never turns into an answer or a default.
 */
final class AskLoop {

    private static final char LOST = '\uFFFD';

    private final String command;
    private final Dialog dialog;
    private final boolean quiet;
    private final RunStop stop;
    private final PrintWriter output;
    private final PrintWriter errors;

    AskLoop(String command, Dialog dialog, boolean quiet, RunStop stop, PrintWriter output,
            PrintWriter errors) {
        this.command = Objects.requireNonNull(command, "command");
        this.dialog = Objects.requireNonNull(dialog, "dialog");
        this.quiet = quiet;
        this.stop = Objects.requireNonNull(stop, "stop");
        this.output = Objects.requireNonNull(output, "output");
        this.errors = Objects.requireNonNull(errors, "errors");
    }

    // Null only for a skippable question that nobody can answer or whose input ended.
    <V, R> R ask(Question<V, R> question) {
        requireNotStopped();
        Terminal terminal = dialog.terminal();
        if (terminal == null || quiet) {
            return unanswered(question, NoAnswerReason.NOBODY);
        }
        if (dialog.isEnded()) {
            return unanswered(question, NoAnswerReason.END_OF_INPUT);
        }
        Reply<R> outcome;
        // One question with all its tries, so that two threads never mix theirs.
        synchronized (terminal) {
            outcome = askAt(terminal, question);
        }
        if (outcome.isInterrupted()) {
            // Outside the lock: a cleanup can wait for a thread that asks on this terminal.
            stop.request();
            throw noAnswer(NoAnswerReason.INTERRUPTED);
        }
        return outcome.isAnswer() ? outcome.value() : null;
    }

    // An end() result stands for a skipped question, interrupted() for a broken off read.
    private <V, R> Reply<R> askAt(Terminal terminal, Question<V, R> question) {
        requireNotStopped();
        if (dialog.isEnded()) {
            return replyOf(unanswered(question, NoAnswerReason.END_OF_INPUT));
        }
        if (!terminal.isInteractive()) {
            return replyOf(unanswered(question, NoAnswerReason.NOBODY));
        }
        int tries = dialog.tries();
        String prompt = question.prompt;
        for (int attempt = 0; attempt < tries; attempt++) {
            if (attempt == 1) {
                prompt = question.retry.get() + question.prompt;
            }
            Reply<V> reply = read(terminal, question.reading, prompt);
            V typed = reply.isAnswer() ? reply.value() : null;
            R result = null;
            try {
                // An answer or an end that arrives together with a stop is not used.
                requireNotStopped();
                if (reply.isInterrupted()) {
                    return Reply.interrupted();
                }
                if (reply.isEnd()) {
                    dialog.markEnded();
                    return replyOf(unanswered(question, NoAnswerReason.END_OF_INPUT));
                }
                result = accept(question, typed);
            } finally {
                Object received = typed;
                // Cleared unless it is what the caller gets, also when something was thrown.
                if (typed != null && received != result) {
                    question.reading.clear(typed);
                }
            }
            if (result != null) {
                return Reply.answer(result);
            }
        }
        throw noAnswer(NoAnswerReason.TRIES_USED);
    }

    private <V> Reply<V> read(Terminal terminal, Reading<V> reading, String prompt) {
        output.flush();
        errors.flush();
        if (!stop.openQuestion()) {
            throw noAnswer(NoAnswerReason.INTERRUPTED);
        }
        try {
            return Objects.requireNonNull(reading.read(terminal, prompt), reading.nullReply());
        } finally {
            stop.closeQuestion();
        }
    }

    // Null when the answer is refused.
    private static <V, R> R accept(Question<V, R> question, V typed) {
        if (question.reading.hasLost(typed)) {
            return null;
        }
        if (question.fallback != null && question.reading.isEmpty(typed)) {
            return question.fallback;
        }
        return question.accept.apply(typed);
    }

    private <V, R> R unanswered(Question<V, R> question, NoAnswerReason reason) {
        if (question.fallback != null || question.skippable) {
            return question.fallback;
        }
        throw noAnswer(reason);
    }

    private void requireNotStopped() {
        if (stop.isRequested()) {
            throw noAnswer(NoAnswerReason.INTERRUPTED);
        }
    }

    private DiwanConsoleNoAnswerException noAnswer(NoAnswerReason reason) {
        return new DiwanConsoleNoAnswerException(command, reason);
    }

    private static <R> Reply<R> replyOf(R result) {
        return result == null ? Reply.<R>end() : Reply.answer(result);
    }

    // What one kind of question gives the loop.
    static final class Question<V, R> {

        private final Reading<V> reading;
        private final String prompt;
        // Gives null to refuse; never sees an answer with a lost character.
        private final Function<? super V, ? extends R> accept;
        // Null when there is no default.
        private final R fallback;
        // The text put before the prompt from the second try on.
        private final Supplier<String> retry;
        // Without an answer it gives null instead of an error.
        private final boolean skippable;

        private Question(Reading<V> reading, String prompt,
                Function<? super V, ? extends R> accept, R fallback, Supplier<String> retry,
                boolean skippable) {
            this.reading = reading;
            this.prompt = prompt;
            this.accept = accept;
            this.fallback = fallback;
            this.retry = retry;
            this.skippable = skippable;
        }

        static <V, R> Question<V, R> required(Reading<V> reading, String prompt,
                Function<? super V, ? extends R> accept, R fallback, Supplier<String> retry) {
            return new Question<V, R>(reading, prompt, accept, fallback, retry, false);
        }

        static <V, R> Question<V, R> skippable(Reading<V> reading, String prompt,
                Function<? super V, ? extends R> accept, Supplier<String> retry) {
            return new Question<V, R>(reading, prompt, accept, null, retry, true);
        }
    }

    // How an answer is read and looked at: as a line of text or as hidden characters.
    abstract static class Reading<V> {

        static final Reading<String> PLAIN = new Reading<String>() {
            @Override
            Reply<String> read(Terminal terminal, String prompt) {
                return terminal.readLine(prompt);
            }

            @Override
            String nullReply() {
                return "Terminal.readLine returned null";
            }

            @Override
            boolean isEmpty(String typed) {
                return typed.isEmpty();
            }

            @Override
            boolean hasLost(String typed) {
                return typed.indexOf(LOST) >= 0;
            }

            @Override
            void clear(String typed) {
                // A text cannot be cleared.
            }
        };

        static final Reading<char[]> HIDDEN = new Reading<char[]>() {
            @Override
            Reply<char[]> read(Terminal terminal, String prompt) {
                return terminal.readHidden(prompt);
            }

            @Override
            String nullReply() {
                return "Terminal.readHidden returned null";
            }

            @Override
            boolean isEmpty(char[] typed) {
                return typed.length == 0;
            }

            // Looked for in the array, so that no String of a hidden answer is ever made.
            @Override
            boolean hasLost(char[] typed) {
                for (char c : typed) {
                    if (c == LOST) {
                        return true;
                    }
                }
                return false;
            }

            @Override
            void clear(char[] typed) {
                Arrays.fill(typed, '\0');
            }
        };

        abstract Reply<V> read(Terminal terminal, String prompt);

        abstract String nullReply();

        abstract boolean isEmpty(V typed);

        abstract boolean hasLost(V typed);

        abstract void clear(V typed);
    }
}
