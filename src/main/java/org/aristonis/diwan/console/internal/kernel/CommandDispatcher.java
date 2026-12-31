// --- about start ---
// desc: Does the work of the console entry: start steps, lookup, depth, flags, what a run
//   carries, the hooks around a command, its stop, failure lines, flush and end steps; not
//   exported.
// outline: CommandDispatcher (handle, handleStoppable, call, commandNames, bootstrap,
//   terminate, newRunStop, release, stop, requestStop)
// --- about end ---
package org.aristonis.diwan.console.internal.kernel;

import java.io.PrintWriter;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Objects;
import java.util.function.Consumer;
import java.util.function.Function;
import org.aristonis.diwan.console.AroundStep;
import org.aristonis.diwan.console.Command;
import org.aristonis.diwan.console.EndStep;
import org.aristonis.diwan.console.StartStep;
import org.aristonis.diwan.console.Verbosity;
import org.aristonis.diwan.console.internal.config.Settings;
import org.aristonis.diwan.console.internal.run.CommandRunner;
import org.aristonis.diwan.console.internal.run.RunContext;
import org.aristonis.diwan.console.internal.run.RunFrame;
import org.aristonis.diwan.console.internal.stop.KernelStop;
import org.aristonis.diwan.console.internal.stop.RunStop;
import org.aristonis.diwan.console.internal.token.RunFlags;
import org.aristonis.diwan.console.terminal.Terminal;

/**
 * Runs commands by name with the rules of {@code ConsoleKernel}; the public kernel hands every
 * method of that contract to one object of this class.
 *
 * <p>Only a run at a terminal gets colour and can ask; a run with writers, or from code, is plain.
 * A command and the commands it calls share one stop.
 *
 * <p>Thread safety: safe to share. The only state of a run kept in a field is its stop, until it
 * is released; the nesting level and the terminate mark belong to the thread.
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
    private final List<AroundStep> aroundSteps;
    private final Failures failures;
    private final Settings settings;
    private final KernelStop kernelStop;
    private final CallDepth depth = new CallDepth();

    /**
     * Creates the dispatcher of one kernel. The lists are copied, and no step or hook runs yet.
     *
     * @param registry the commands by name
     * @param defaultCommand the name that an empty command line runs
     * @param screens the help and version texts, or {@code null} when the built-ins are off:
     *     then no help or version flag is read
     * @param startSteps the steps that prepare the application, in the order they run
     * @param endSteps the steps that end a command-line run, in the order they run
     * @param aroundSteps the hooks around each outermost command that is not built in, the outer
     *     one first
     * @param receiver the receiver of causes, or {@code null} for none
     * @param settings the settings, read at each use and never loaded here: loading them belongs
     *     to a start step
     * @throws NullPointerException if {@code registry}, {@code defaultCommand}, a list, a step,
     *     a hook or {@code settings} is {@code null}
     */
    public CommandDispatcher(
            CommandRegistry registry,
            String defaultCommand,
            Screens screens,
            List<StartStep> startSteps,
            List<EndStep> endSteps,
            List<AroundStep> aroundSteps,
            Consumer<? super Throwable> receiver,
            Settings settings) {
        this.registry = Objects.requireNonNull(registry, "registry");
        this.defaultCommand = Objects.requireNonNull(defaultCommand, "defaultCommand");
        this.screens = screens;
        this.bootstrap = new Bootstrap(startSteps);
        this.endSteps = new ArrayList<>(Objects.requireNonNull(endSteps, "endSteps"));
        this.endSteps.forEach(step -> Objects.requireNonNull(step, "step"));
        this.aroundSteps =
                new ArrayList<>(Objects.requireNonNull(aroundSteps, "aroundSteps"));
        this.aroundSteps.forEach(step -> Objects.requireNonNull(step, "step"));
        this.failures = new Failures(receiver);
        this.settings = Objects.requireNonNull(settings, "settings");
        this.kernelStop = new KernelStop(failures::reportOrLog);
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
     * @throws Error the {@code Error} of a start step, a command, a hook, a writer or a
     *     cleanup
     */
    public int handle(List<String> arguments, PrintWriter output, PrintWriter errors) {
        boolean outermost = startHandle();
        requireWriters(output, errors);
        List<String> words = copyOf(arguments);
        return handleWithOwnStop(
                words, stop -> RunFrame.plain(output, errors, Verbosity.NORMAL, stop), outermost);
    }

    /**
     * Runs the command line like the form with two writers, over the writers of a terminal, so
     * that the run can ask and takes the colour the terminal gives. The terminal is read before
     * the start steps, each of its writers and colour answers once.
     *
     * @param arguments the words, command name first; empty for the default command
     * @param terminal the terminal of the run
     * @return the status from 0 to 255; 1 for any exception of the run
     * @throws NullPointerException if an argument, a word or a writer of {@code terminal} is
     *     {@code null}
     * @throws RuntimeException what {@code terminal} throws while it is read, unchanged
     * @throws Error the {@code Error} of a start step, a command, a hook, a writer or a
     *     cleanup
     */
    public int handle(List<String> arguments, Terminal terminal) {
        boolean outermost = startHandle();
        Function<RunStop, RunFrame> frame = readTerminal(terminal);
        List<String> words = copyOf(arguments);
        return handleWithOwnStop(words, frame, outermost);
    }

    /**
     * Runs the command line like {@link #handle(List, Terminal)} with a stop that the caller
     * made, so that it can reach this run alone. The stop is not released.
     *
     * @param arguments the words, command name first; empty for the default command
     * @param terminal the terminal of the run
     * @param stop a stop from {@link #newRunStop()}
     * @return the status from 0 to 255; 1 for any exception of the run
     * @throws NullPointerException if an argument, a word or a writer of {@code terminal} is
     *     {@code null}
     * @throws RuntimeException what {@code terminal} throws while it is read, unchanged
     * @throws Error the {@code Error} of a start step, a command, a hook, a writer or a
     *     cleanup
     */
    public int handleStoppable(List<String> arguments, Terminal terminal, RunStop stop) {
        boolean outermost = startHandle();
        Objects.requireNonNull(stop, "stop");
        Function<RunStop, RunFrame> frame = readTerminal(terminal);
        List<String> words = copyOf(arguments);
        return handleFrame(words, frame.apply(stop), outermost);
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
     * @throws org.aristonis.diwan.contracts.error.DiwanException if the start steps, the command,
     *     a hook or a flush fail, or the command cannot be run
     * @throws Error the {@code Error} of a start step, a command, a hook, a writer or a
     *     cleanup
     */
    public int call(
            String command, List<String> arguments, PrintWriter output, PrintWriter errors) {
        Objects.requireNonNull(command, "command");
        RunStop stop = kernelStop.newRun();
        try {
            return callAt(command, arguments,
                    RunFrame.plain(output, errors, Verbosity.NORMAL, stop));
        } finally {
            kernelStop.release(stop);
        }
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

    /**
     * Creates the stop of one outermost run, for {@link #handleStoppable}. The caller releases it.
     *
     * @return the stop, already requested when this kernel is
     */
    public RunStop newRunStop() {
        return kernelStop.newRun();
    }

    /**
     * Forgets the stop of a run that has ended.
     *
     * @param stop a stop from {@link #newRunStop()}
     * @throws NullPointerException if {@code stop} is {@code null}
     */
    public void release(RunStop stop) {
        kernelStop.release(stop);
    }

    /**
     * Returns the stop of this kernel.
     *
     * @return the stop that reaches every live run
     */
    public KernelStop stop() {
        return kernelStop;
    }

    /**
     * Requests the stop of every live and every later run, and runs the pending cleanups on this
     * thread.
     *
     * @throws Error the first {@code Error} of a cleanup, after the others ran
     */
    public void requestStop() {
        kernelStop.request();
    }

    private boolean startHandle() {
        boolean outermost = !depth.isInside();
        // Before the checks: a refused run must not leave the mark of an earlier one behind.
        if (outermost) {
            depth.clearMark();
        }
        return outermost;
    }

    // All that can refuse the terminal happens here; only the stop is left for the frame.
    private Function<RunStop, RunFrame> readTerminal(Terminal terminal) {
        Objects.requireNonNull(terminal, "terminal");
        PrintWriter output = terminal.output();
        PrintWriter errors = terminal.errors();
        requireWriters(output, errors);
        boolean colorOutput = terminal.isColorOutput();
        boolean colorErrors = terminal.isColorErrors();
        return stop -> RunFrame.atTerminal(terminal, output, errors, colorOutput, colorErrors,
                settings::questionTries, stop);
    }

    private int handleWithOwnStop(
            List<String> words, Function<RunStop, RunFrame> frame, boolean outermost) {
        RunStop stop = kernelStop.newRun();
        try {
            return handleFrame(words, frame.apply(stop), outermost);
        } finally {
            kernelStop.release(stop);
        }
    }

    private int handleFrame(List<String> words, RunFrame frame, boolean outermost) {
        PrintWriter output = frame.output();
        PrintWriter errors = frame.errors();
        Integer status;
        try {
            status = statusOrReport(words, frame, outermost);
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

    // Null stands for a run that failed and has its line.
    private Integer statusOrReport(List<String> words, RunFrame frame, boolean outermost) {
        try {
            bootstrap.run();
            // After the start steps, so that a failed start runs no end step.
            if (outermost) {
                depth.mark();
            }
            boolean isEmpty = words.isEmpty();
            String name = isEmpty ? defaultCommand : words.get(0);
            List<String> rest = isEmpty ? words : words.subList(1, words.size());
            return run(name, rest, frame);
        } catch (Exception failure) {
            keepInterrupt(failure);
            failures.writeLine(failure, frame.errors());
            failures.report(failure);
            return null;
        }
    }

    // Also the way of a call from inside a command, with the frame of that command. The stop of
    // the frame is released by whoever made it, never here.
    private int callAt(String command, List<String> arguments, RunFrame frame) {
        Objects.requireNonNull(command, "command");
        Objects.requireNonNull(frame, "frame");
        List<String> words = copyOf(arguments);
        PrintWriter output = frame.output();
        PrintWriter errors = frame.errors();
        int status;
        try {
            bootstrap.run();
            status = run(command, words, frame);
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

    private int run(String name, List<String> words, RunFrame outer) throws Exception {
        Command command = registry.find(name);
        // The name was found, so it is a registered one and safe to show.
        int level = depth.enter(name, settings.maxCallDepth());
        try {
            boolean isHooked =
                    level == 1 && !aroundSteps.isEmpty() && !registry.isBuiltIn(command);
            RunFlags flags = RunFlags.of(words);
            RunFrame frame = outer.at(flags.level(outer.level()));
            if (flags.isNoInteraction()) {
                frame = frame.withoutAsking();
            }
            RunContext context = new RunContext(frame, this::callAt);
            return runAndClose(command, words, flags, context, isHooked);
        } finally {
            depth.leave();
        }
    }

    private int runAndClose(Command command, List<String> words, RunFlags flags,
            RunContext context, boolean isHooked) throws Exception {
        int status;
        try {
            status = screenOrCommand(command, words, flags, context, isHooked);
        } catch (Exception failure) {
            closeAfterFailure(context, failure);
            throw failure;
        } catch (Throwable passing) {
            // An Error of a cleanup must not replace the one that is on its way.
            Failures.runWhileErrorPasses(context::close);
            throw passing;
        }
        context.close();
        return status;
    }

    // An Error of a cleanup passes, so the failure of the command leaves its trace here.
    private void closeAfterFailure(RunContext context, Exception failure) {
        try {
            context.close();
        } catch (Error serious) {
            keepInterrupt(failure);
            Failures.runWhileErrorPasses(() -> failures.reportOrLog(failure));
            throw serious;
        }
    }

    private int screenOrCommand(Command command, List<String> words, RunFlags flags,
            RunContext context, boolean isHooked) throws Exception {
        if (screens != null && flags.isHelp()) {
            screens.help(command, context.output());
            return SUCCESS_STATUS;
        }
        if (screens != null && flags.isVersion()) {
            screens.version(context.output());
            return SUCCESS_STATUS;
        }
        if (!isHooked) {
            return CommandRunner.run(command, words, context);
        }
        AroundStep around = AroundSteps.of(aroundSteps, command.spec().name());
        return CommandRunner.run(command, words, context, around);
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
