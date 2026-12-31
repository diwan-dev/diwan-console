// --- about start ---
// desc: A terminal for the question tests: scripted replies, a hook that runs inside a read, the
//   prompts, the hidden arrays it gave out and writers of its own.
// outline: FakeTerminal, answering, answeringHidden, replying, onRead, notInteractive, prompts,
//   reads, givenSecrets, outputText, errorText
// --- about end ---
package org.aristonis.diwan.console.internal.ask;

import java.io.PrintWriter;
import java.io.StringWriter;
import java.util.ArrayList;
import java.util.List;
import java.util.Queue;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.CopyOnWriteArrayList;
import org.aristonis.diwan.console.terminal.Reply;
import org.aristonis.diwan.console.terminal.Terminal;

// Nothing here is synchronized on the terminal itself, whose monitor the asker holds.
class FakeTerminal implements Terminal {

    private final Queue<Reply<?>> replies = new ConcurrentLinkedQueue<>();
    private final List<String> prompts = new CopyOnWriteArrayList<>();
    private final List<char[]> givenSecrets = new CopyOnWriteArrayList<>();
    private final StringWriter outputBuffer = new StringWriter();
    private final StringWriter errorBuffer = new StringWriter();
    private final PrintWriter output = new PrintWriter(outputBuffer);
    private final PrintWriter errors = new PrintWriter(errorBuffer);
    private volatile Runnable hook = () -> { };
    private volatile boolean interactive = true;

    static FakeTerminal answering(String... answers) {
        FakeTerminal terminal = new FakeTerminal();
        for (String answer : answers) {
            terminal.replying(Reply.answer(answer));
        }
        return terminal;
    }

    static FakeTerminal answeringHidden(String... answers) {
        FakeTerminal terminal = new FakeTerminal();
        for (String answer : answers) {
            terminal.replying(Reply.answer(answer.toCharArray()));
        }
        return terminal;
    }

    FakeTerminal replying(Reply<?> reply) {
        replies.add(reply);
        return this;
    }

    FakeTerminal onRead(Runnable action) {
        hook = action;
        return this;
    }

    FakeTerminal notInteractive() {
        interactive = false;
        return this;
    }

    List<String> prompts() {
        return new ArrayList<>(prompts);
    }

    int reads() {
        return prompts.size();
    }

    List<char[]> givenSecrets() {
        return new ArrayList<>(givenSecrets);
    }

    String outputText() {
        return outputBuffer.toString();
    }

    String errorText() {
        return errorBuffer.toString();
    }

    @Override
    public PrintWriter output() {
        return output;
    }

    @Override
    public PrintWriter errors() {
        return errors;
    }

    @Override
    public boolean isColorOutput() {
        return false;
    }

    @Override
    public boolean isColorErrors() {
        return false;
    }

    @Override
    public boolean isInteractive() {
        return interactive;
    }

    @Override
    @SuppressWarnings("unchecked")
    public Reply<String> readLine(String prompt) {
        return (Reply<String>) next(prompt);
    }

    @Override
    @SuppressWarnings("unchecked")
    public Reply<char[]> readHidden(String prompt) {
        Reply<char[]> reply = (Reply<char[]>) next(prompt);
        if (reply.isAnswer()) {
            givenSecrets.add(reply.value());
        }
        return reply;
    }

    private Reply<?> next(String prompt) {
        prompts.add(prompt);
        hook.run();
        Reply<?> reply = replies.poll();
        return reply == null ? Reply.end() : reply;
    }
}
