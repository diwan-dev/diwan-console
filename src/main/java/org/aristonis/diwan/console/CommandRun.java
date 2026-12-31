// --- about start ---
// desc: One run of a command: values, typed words, writers, level, status lines, questions,
//   calls, failing and the stop.
// outline: CommandRun (command, get, tokens, output, errors, shows, styled, ask,
//   isStopRequested, awaitStop, onStop, call, callSilently, fail, toString)
// --- about end ---
package org.aristonis.diwan.console;

import java.io.PrintWriter;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Objects;
import org.aristonis.diwan.console.exception.BadDefinitionReason;
import org.aristonis.diwan.console.exception.DiwanConsoleBadDefinitionException;
import org.aristonis.diwan.console.exception.DiwanConsoleCommandFailedException;
import org.aristonis.diwan.console.input.Input;
import org.aristonis.diwan.console.internal.run.RunContext;
import org.aristonis.diwan.console.internal.token.InputValues;

/**
 * One run of a command, as its {@link CommandBody} sees it.
 *
 * <p>Thread safety: a run belongs to one run of the command and to one thread.
 */
public final class CommandRun {

    private final String command;
    private final List<String> tokens;
    private final InputValues values;
    private final RunContext context;

    CommandRun(String command, List<String> tokens, InputValues values, RunContext context) {
        this.command = command;
        this.tokens = tokens;
        this.values = values;
        this.context = context;
    }

    /**
     * Returns the main name of the command, also when an alias was asked for.
     *
     * @return the name of the command
     */
    public String command() {
        return command;
    }

    /**
     * Returns the value of an input in this run.
     *
     * <p>A copy of an input made by {@code description} or {@code shortName} reads the same
     * value as the input it was made from.
     *
     * @param <T> the type of the value
     * @param input an input of the command
     * @return the typed value, or the value the input has when nothing was typed
     * @throws NullPointerException if {@code input} is {@code null}
     * @throws DiwanConsoleBadDefinitionException if the command does not hold the input
     */
    public <T> T get(Input<T> input) {
        Objects.requireNonNull(input, "input");
        if (!values.holds(input)) {
            throw new DiwanConsoleBadDefinitionException(
                    input.name(), BadDefinitionReason.UNKNOWN_INPUT);
        }
        // The reader stores under an input only a value of that input's type.
        @SuppressWarnings("unchecked")
        T value = (T) values.valueOf(input);
        return value;
    }

    /**
     * Returns every word typed after the command name, unchanged.
     *
     * @return the words in the order typed, unmodifiable
     */
    public List<String> tokens() {
        return tokens;
    }

    /**
     * Returns the writer for the result of the command.
     *
     * <p>Never close it, and never write to {@code System.out} instead: the text would miss the
     * writer that the caller of the command reads. Text can wait in the caller's writer until it
     * is flushed, so a long-running command calls {@code flush()}.
     *
     * @return the writer of the caller, or, when the level is {@link Verbosity#QUIET}, a writer
     *     of this run that drops the text
     */
    public PrintWriter output() {
        return context.output();
    }

    /**
     * Returns the writer for warnings and errors.
     *
     * <p>Never close it, and never write to {@code System.err} instead: the text would miss the
     * writer that the caller of the command reads.
     *
     * @return the writer of the caller, at every level
     */
    public PrintWriter errors() {
        return context.errors();
    }

    /**
     * Tells whether this run shows what belongs to a level.
     *
     * @param level the lowest level at which the text is shown
     * @return {@code true} if the level of this run is {@code level} or one that shows more
     * @throws NullPointerException if {@code level} is {@code null}
     */
    public boolean shows(Verbosity level) {
        Objects.requireNonNull(level, "level");
        return context.level().compareTo(level) >= 0;
    }

    /**
     * Returns the coloured status lines and the table of this run.
     *
     * @return the styled output over the writers of this run
     */
    public StyledOutput styled() {
        return new StyledOutput(context.output(), context.errors(), context.isColorOutput(),
                context.isColorErrors());
    }

    /**
     * Returns the questions this command can ask.
     *
     * @return the questions of this run
     */
    public Prompt ask() {
        return new Prompt(context.asker(command));
    }

    /**
     * Tells whether the command is asked to stop.
     *
     * <p>A command that uses this method, {@link #awaitStop} or {@link #onStop} is expected to
     * end by itself, so Ctrl+C then waits for it, up to the stop limit of the kernel. Ctrl+C
     * waits only from the first such call on, so a command that takes part makes one before its
     * first piece of work.
     *
     * @return {@code true} once a stop was requested
     */
    public boolean isStopRequested() {
        context.stop().takePart();
        return context.stop().isRequested();
    }

    /**
     * Waits until the command is asked to stop, but not longer than the given time. It takes
     * the place of a sleep in a command that works in rounds.
     *
     * <p>A command that uses this method, {@link #isStopRequested} or {@link #onStop} is
     * expected to end by itself, so Ctrl+C then waits for it, up to the stop limit of the
     * kernel. Ctrl+C waits only from the first such call on, so a command that takes part makes
     * one before its first piece of work.
     *
     * @param timeout the longest time to wait; zero or negative does not wait
     * @return {@code true} if a stop was requested, {@code false} if the time passed first
     * @throws InterruptedException if this thread is or gets interrupted
     * @throws NullPointerException if {@code timeout} is {@code null}
     */
    public boolean awaitStop(Duration timeout) throws InterruptedException {
        context.stop().takePart();
        return context.stop().await(timeout);
    }

    /**
     * Registers code that runs when the command is asked to stop, such as closing a socket that
     * the command waits on.
     *
     * <p>The code registered last runs first, and each registration runs at most once. When the
     * stop was requested already, it runs at once on this thread. When the stop comes from a
     * signal, it runs on another thread than the command. It may close something, set a flag or
     * write; it must not ask, call a command or wait for the command. It is dropped when the run
     * ends without a stop. An exception it throws does not stop the others: the kernel reports
     * it and never prints its message.
     *
     * <p>Registering makes Ctrl+C wait for this command, up to the stop limit of the kernel.
     * Ctrl+C waits only from the first call of this method, {@link #isStopRequested} or
     * {@link #awaitStop} on, so a command that takes part makes one before its first piece of
     * work. A hook around commands that calls one of them makes Ctrl+C wait for every command it
     * encloses.
     *
     * <p>A cleanup stays registered until it is removed or the run ends. The run ends after the
     * hooks around the command, so remove a cleanup that must not run while they finish. A
     * long-running command registers one cleanup for each job and removes it when the job is done.
     * The command still takes part in the stop after it removed its last cleanup.
     *
     * <pre>{@code
     * while (!run.isStopRequested()) {
     *     try (Job job = nextJob()) {
     *         // A stop that came before this registration closes the job at once.
     *         Registration cleanup = run.onStop(job::close);
     *         try {
     *             if (!run.isStopRequested()) {
     *                 work(job);
     *             }
     *         } finally {
     *             cleanup.remove();
     *         }
     *     }
     * }
     * }</pre>
     *
     * <p>The job of this loop can be closed by the cleanup and by the loop, also at the same time
     * on two threads, so its {@code close} must allow that.
     *
     * @param cleanup the code
     * @return the handle that takes this cleanup back
     * @throws NullPointerException if {@code cleanup} is {@code null}
     * @throws Error the {@code Error} of a cleanup that runs at once
     */
    public Registration onStop(Runnable cleanup) {
        context.stop().takePart();
        Runnable takeBack = context.onStop(cleanup);
        return takeBack::run;
    }

    /**
     * Runs another command with the two writers of the caller and the level of this run.
     *
     * <p>A quiet run hands on the writer of the caller and the quiet level, not its own writer
     * that drops text. A status other than 0 is returned and not thrown. A call made from
     * another thread is a new run of its own, not a call inside this one.
     *
     * <p>The called command shares the colour, the asking and the stop of this run.
     *
     * <p>The name is a fixed text of the developer and never typed input, because an unknown name
     * is written in the error. The help, version and level words, {@code -n} and
     * {@code --no-interaction} are read from the arguments too, so {@code --} goes before a value
     * that came from input.
     *
     * @param command the name of the command
     * @param arguments the words after the name; the array is copied
     * @return the exit status of that command
     * @throws NullPointerException if {@code command}, {@code arguments} or one of its words is
     *     {@code null}
     * @throws org.aristonis.diwan.contracts.error.DiwanException if that command cannot be run
     *     or fails; an {@link Error} of it passes unchanged
     */
    public int call(String command, String... arguments) {
        return callWith(command, arguments, false);
    }

    /**
     * Runs another command like {@link #call}, and drops what it writes, errors included.
     *
     * <p>The called command never asks: a question there takes its default or gets no answer.
     * It shares the stop of this run.
     *
     * <p>The name is a fixed text of the developer and never typed input, because an unknown name
     * is written in the error. The help, version and level words, {@code -n} and
     * {@code --no-interaction} are read from the arguments too, so {@code --} goes before a value
     * that came from input.
     *
     * @param command the name of the command
     * @param arguments the words after the name; the array is copied
     * @return the exit status of that command
     * @throws NullPointerException if {@code command}, {@code arguments} or one of its words is
     *     {@code null}
     * @throws org.aristonis.diwan.contracts.error.DiwanException if that command cannot be run
     *     or fails; an {@link Error} of it passes unchanged
     */
    public int callSilently(String command, String... arguments) {
        return callWith(command, arguments, true);
    }

    private int callWith(String name, String[] arguments, boolean silent) {
        Objects.requireNonNull(name, "command");
        List<String> words =
                new ArrayList<>(Arrays.asList(Objects.requireNonNull(arguments, "arguments")));
        for (String word : words) {
            Objects.requireNonNull(word, "arguments");
        }
        return context.call(name, Collections.unmodifiableList(words), silent);
    }

    /**
     * Stops the command by throwing {@link DiwanConsoleCommandFailedException}.
     *
     * <p>This method never returns. It declares a return type so that
     * {@code throw run.fail("...")} compiles where the compiler must see the end of a branch.
     *
     * @param message why the command stops: a fixed text without typed input, used as given
     *     and never as a format
     * @return nothing, because the method always throws
     * @throws NullPointerException if {@code message} is {@code null}
     * @throws DiwanConsoleCommandFailedException always, when {@code message} is not
     *     {@code null}
     */
    public DiwanConsoleCommandFailedException fail(String message) {
        throw new DiwanConsoleCommandFailedException(command, message);
    }

    /**
     * Returns the kind and the command name, never a typed word or a value.
     *
     * @return the short description of this run
     */
    @Override
    public String toString() {
        return "command run " + command;
    }
}
