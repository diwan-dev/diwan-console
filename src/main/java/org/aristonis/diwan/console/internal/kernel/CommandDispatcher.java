// --- about start ---
// desc: Does the work of the console entry: start steps, lookup, depth, flags, failure lines,
//   flush and end steps; not exported.
// outline: CommandDispatcher (handle, call, commandNames, bootstrap, terminate)
// --- about end ---
package org.aristonis.diwan.console.internal.kernel;

import java.io.PrintWriter;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Objects;
import java.util.function.Consumer;
import org.aristonis.diwan.console.Command;
import org.aristonis.diwan.console.EndStep;
import org.aristonis.diwan.console.StartStep;
import org.aristonis.diwan.console.Verbosity;
import org.aristonis.diwan.console.internal.run.CommandRunner;
import org.aristonis.diwan.console.internal.run.RunContext;
import org.aristonis.diwan.console.internal.token.RunFlags;

/**
 * Runs commands by name with the rules of {@code ConsoleKernel}; the public kernel hands every
 * method of that contract to one object of this class.
 *
 * <p>Thread safety: safe to share. Nothing of a run is kept in a field; the nesting level and the
 * terminate mark belong to the thread.
 */
public final class CommandDispatcher {

    /** The name of the command that lists the commands. */
    public static final String LIST_NAME = "list";

    private static final int SUCCESS_STATUS = 0;
    private static final int FAILURE_STATUS = 1;
    private static final String ARGUMENTS = "arguments";

    private final CommandRegistry registry;
    private final String defaultCommand;
    private final Screens screens;
    private final Bootstrap bootstrap;
    private final List<EndStep> endSteps;
    private final Failures failures;
    private final int maxCallDepth;
    private final CallDepth depth = new CallDepth();

    /**
     * Creates the dispatcher of one kernel. Both lists are copied, and no step runs yet.
     *
     * @param registry the commands by name
     * @param defaultCommand the name that an empty command line runs
     * @param screens the help and version texts, or {@code null} when the built-ins are off:
     *     then no help or version flag is read
     * @param startSteps the steps that prepare the application, in the order they run
     * @param endSteps the steps that end a command-line run, in the order they run
     * @param receiver the receiver of causes, or {@code null} for none
     * @param maxCallDepth the number of nested levels allowed, at least 1
     * @throws NullPointerException if {@code registry}, {@code defaultCommand}, a list or a step
     *     is {@code null}
     */
    public CommandDispatcher(
            CommandRegistry registry,
            String defaultCommand,
            Screens screens,
            List<StartStep> startSteps,
            List<EndStep> endSteps,
            Consumer<? super Throwable> receiver,
            int maxCallDepth) {
        this.registry = Objects.requireNonNull(registry, "registry");
        this.defaultCommand = Objects.requireNonNull(defaultCommand, "defaultCommand");
        this.screens = screens;
        this.bootstrap = new Bootstrap(startSteps);
        this.endSteps = new ArrayList<>(Objects.requireNonNull(endSteps, "endSteps"));
        this.endSteps.forEach(step -> Objects.requireNonNull(step, "step"));
        this.failures = new Failures(receiver);
        this.maxCallDepth = maxCallDepth;
    }

    /**
     * Runs the command line as {@code ConsoleKernel.handle} describes, and remembers on this
     * thread that {@link #terminate} has a run to end.
     *
     * @param arguments the words, command name first; empty for the default command
     * @param output the writer for the result
     * @param errors the writer for the failure line, warnings and errors
     * @return the status from 0 to 255; 1 for any exception
     * @throws NullPointerException if an argument or a word is {@code null}
     * @throws Error the {@code Error} of a start step, a command or a writer
     */
    public int handle(List<String> arguments, PrintWriter output, PrintWriter errors) {
        boolean outermost = !depth.isInside();
        // Before the checks: a refused run must not leave the mark of an earlier one behind.
        if (outermost) {
            depth.clearMark();
        }
        requireWriters(output, errors);
        List<String> words = copyOf(arguments);
        Integer status;
        try {
            status = statusOrReport(words, output, errors, outermost);
        } catch (Error passing) {
            Failures.runWhileErrorPasses(() -> flushAfterFailure(output, errors));
            throw passing;
        }
        if (status == null) {
            flushAfterFailure(output, errors);
            return FAILURE_STATUS;
        }
        return flushAfterSuccess(status, output, errors);
    }

    /**
     * Runs one command from code as {@code ConsoleKernel.call} describes.
     *
     * @param command the exact command name
     * @param arguments the words after the name
     * @param output the writer for the result
     * @param errors the writer for warnings and errors
     * @return the status from 0 to 255
     * @throws NullPointerException if an argument or a word is {@code null}
     * @throws org.aristonis.diwan.contracts.error.DiwanException if the start steps, the command
     *     or a flush fail, or the command cannot be run
     * @throws Error the {@code Error} of a start step, a command or a writer
     */
    public int call(
            String command, List<String> arguments, PrintWriter output, PrintWriter errors) {
        return callAt(command, arguments, output, errors, Verbosity.NORMAL);
    }

    /**
     * Returns every name that runs a command, after the start steps.
     *
     * @return the names as {@link CommandRegistry#names()} gives them
     * @throws org.aristonis.diwan.contracts.error.DiwanException if the start steps fail
     * @throws Error the {@code Error} of a start step
     */
    public List<String> commandNames() {
        bootstrap.run();
        return registry.names();
    }

    /**
     * Runs the start steps once, as {@code ConsoleKernel.bootstrap} describes.
     *
     * @throws org.aristonis.diwan.contracts.error.DiwanException if a step fails
     * @throws Error the {@code Error} of a step
     */
    public void bootstrap() {
        bootstrap.run();
    }

    /**
     * Runs the end steps for the command-line run of this thread. It does nothing inside a
     * command, or when no such run is left to end.
     *
     * <p>Each step gets its own unmodifiable copy of the words. An exception of a step goes to
     * the receiver or the log, and the next step still runs.
     *
     * @param arguments the words of the run, or {@code null} for an empty list
     * @param status the status of the run
     * @throws Error the {@code Error} of a step, at once
     */
    public void terminate(List<String> arguments, int status) {
        if (depth.isInside() || !depth.takeMark()) {
            return;
        }
        List<String> words = arguments == null
                ? new ArrayList<>()
                : new ArrayList<>(arguments);
        for (EndStep step : endSteps) {
            try {
                step.run(Collections.unmodifiableList(new ArrayList<>(words)), status);
            } catch (Exception failure) {
                keepInterrupt(failure);
                failures.reportOrLog(failure);
            }
        }
    }

    // Null stands for a run that failed and has its line.
    private Integer statusOrReport(
            List<String> words, PrintWriter output, PrintWriter errors, boolean outermost) {
        try {
            bootstrap.run();
            // After the start steps, so that a failed start runs no end step.
            if (outermost) {
                depth.mark();
            }
            boolean isEmpty = words.isEmpty();
            String name = isEmpty ? defaultCommand : words.get(0);
            List<String> rest = isEmpty ? words : words.subList(1, words.size());
            return run(name, rest, output, errors, Verbosity.NORMAL);
        } catch (Exception failure) {
            keepInterrupt(failure);
            failures.writeLine(failure, errors);
            failures.report(failure);
            return null;
        }
    }

    // Also the way of a call from inside a command, at the level of that command.
    private int callAt(String command, List<String> arguments, PrintWriter output,
            PrintWriter errors, Verbosity outer) {
        Objects.requireNonNull(command, "command");
        requireWriters(output, errors);
        List<String> words = copyOf(arguments);
        int status;
        try {
            bootstrap.run();
            status = run(command, words, output, errors, outer);
        } catch (Exception failure) {
            keepInterrupt(failure);
            flushAfterFailure(output, errors);
            throw Failures.toCaller(failure);
        } catch (Error passing) {
            Failures.runWhileErrorPasses(() -> flushAfterFailure(output, errors));
            throw passing;
        }
        Exception late = failures.flush(output, errors);
        if (late != null) {
            keepInterrupt(late);
            throw Failures.toCaller(late);
        }
        return status;
    }

    private int run(String name, List<String> words, PrintWriter output, PrintWriter errors,
            Verbosity outer) throws Exception {
        Command command = registry.find(name);
        // The name was found, so it is a registered one and safe to show.
        depth.enter(name, maxCallDepth);
        try {
            RunFlags flags = RunFlags.of(words);
            RunContext context =
                    new RunContext(output, errors, flags.level(outer), this::callAt);
            if (screens != null && flags.isHelp()) {
                screens.help(command, context.output());
                return SUCCESS_STATUS;
            }
            if (screens != null && flags.isVersion()) {
                screens.version(context.output());
                return SUCCESS_STATUS;
            }
            return CommandRunner.run(command, words, context);
        } finally {
            depth.leave();
        }
    }

    private int flushAfterSuccess(int status, PrintWriter output, PrintWriter errors) {
        Exception late = failures.flush(output, errors);
        if (late == null) {
            return status;
        }
        keepInterrupt(late);
        failures.writeLine(late, errors);
        // Only errors: the line has to leave it, and output may be the writer that failed.
        try {
            errors.flush();
        } catch (Exception again) {
            failures.reportOrLog(again);
        }
        failures.report(late);
        return FAILURE_STATUS;
    }

    // An earlier failure is on its way, so one of a flush must not replace it.
    private void flushAfterFailure(PrintWriter output, PrintWriter errors) {
        Exception late = failures.flush(output, errors);
        if (late != null) {
            keepInterrupt(late);
            failures.reportOrLog(late);
        }
    }

    private static void requireWriters(PrintWriter output, PrintWriter errors) {
        Objects.requireNonNull(output, "output");
        Objects.requireNonNull(errors, "errors");
    }

    private static List<String> copyOf(List<String> arguments) {
        List<String> copy = new ArrayList<>(Objects.requireNonNull(arguments, ARGUMENTS));
        // The copy is checked, not the caller's list, which can change after a check.
        for (String word : copy) {
            Objects.requireNonNull(word, ARGUMENTS);
        }
        return Collections.unmodifiableList(copy);
    }

    private static void keepInterrupt(Exception failure) {
        if (failure instanceof InterruptedException) {
            Thread.currentThread().interrupt();
        }
    }
}
