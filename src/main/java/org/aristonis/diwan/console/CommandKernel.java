// --- about start ---
// desc: The kernel that runs the commands of one application by name, and its builder.
// outline: CommandKernel (DEFAULT_STOP_TIMEOUT, DEFAULT_QUESTION_TRIES, builder, bootstrap,
//   handle, call, commandNames, terminate, requestStop, maxCallDepth, stopTimeout,
//   questionTries), Builder (add, addAll, defaultCommand, withoutBuiltIns, config, atBootstrap,
//   atTerminate, aroundCommand, onFailure, build)
// --- about end ---
package org.aristonis.diwan.console;

import java.io.PrintWriter;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Consumer;
import java.util.function.Supplier;
import org.aristonis.diwan.console.exception.BadDefinitionReason;
import org.aristonis.diwan.console.exception.DiwanConsoleBadDefinitionException;
import org.aristonis.diwan.console.internal.builtin.BuiltIns;
import org.aristonis.diwan.console.internal.config.Settings;
import org.aristonis.diwan.console.internal.kernel.CommandDispatcher;
import org.aristonis.diwan.console.internal.kernel.CommandRegistry;
import org.aristonis.diwan.console.internal.kernel.Screens;
import org.aristonis.diwan.console.internal.stop.KernelStop;
import org.aristonis.diwan.console.internal.stop.RunStop;
import org.aristonis.diwan.console.terminal.Terminal;
import org.aristonis.diwan.contracts.config.ConfigFile;
import org.aristonis.diwan.contracts.config.ConfigSource;
import org.aristonis.diwan.contracts.console.ConsoleKernel;

/**
 * The console kernel of one application: it holds the commands and runs one by its name, from a
 * command line or from code, with the rules of {@link ConsoleKernel}.
 *
 * <p>Build one kernel when the application starts and keep it. A program hands it to
 * {@code ConsoleMain}, which runs the words of the command line at the terminal of the process,
 * ends the run with {@link #terminate} and exits with the status:
 *
 * <pre>{@code
 * public static void main(String[] args) {
 *     CommandKernel kernel = CommandKernel.builder("shop", "2.4.0")
 *             .add(prune, clear)
 *             .atBootstrap(() -> app.start())
 *             .build();
 *     ConsoleMain.exit(kernel, args);
 * }
 * }</pre>
 *
 * <p>Code with its own entry calls {@code handle} and then {@link #terminate} in a
 * {@code finally} block.
 *
 * <p>The kernel brings the commands {@code list}, {@code help}, {@code version} and
 * {@code console:check}, and reads the flags {@code --help}, {@code -h}, {@code --version} and
 * {@code -V} after a command name; {@link Builder#withoutBuiltIns()} turns all of these off. The
 * flags are read from the words of a call from code too, so a word such as {@code --help} that
 * code hands over shows the help, unless the word {@code --} stands before it.
 *
 * <p>Names and aliases that start with {@code console:} are kept for the library, also when the
 * built-in commands are off.
 *
 * <p>Commands may call commands, up to {@link #maxCallDepth()} levels with the first one
 * counted; a deeper call is refused. The limit is {@value ConsoleKernel#DEFAULT_MAX_CALL_DEPTH}
 * unless {@link Builder#config(ConfigSource) configured}.
 *
 * <p>A failure is reported. One that has no other trace, such as a failed end step without a
 * receiver of causes, is logged with {@code java.util.logging} under the logger
 * {@code org.aristonis.diwan.console}, whose default handler writes to standard error.
 *
 * <p>Thread safety: safe to share. Many threads may run commands on one kernel at once. Start
 * steps run once, and every other caller waits for them without a limit, so a start step must not
 * wait for a thread that calls this kernel: that would block both for ever.
 */
public final class CommandKernel implements ConsoleKernel {

    /**
     * How long a stop waits for a command when nothing configures {@code console.stop_timeout}: 30
     * seconds.
     */
    public static final Duration DEFAULT_STOP_TIMEOUT = Duration.ofSeconds(30);

    /**
     * How many answers one question takes when nothing configures
     * {@code console.question_tries}: {@value}.
     */
    public static final int DEFAULT_QUESTION_TRIES = 3;

    private final CommandDispatcher dispatcher;

    private final Settings settings;

    private CommandKernel(CommandDispatcher dispatcher, Settings settings) {
        this.dispatcher = dispatcher;
        this.settings = settings;
    }

    /**
     * Returns a builder of a kernel for one application.
     *
     * @param name the name of the application, shown by the list and version screens
     * @param version the version of the application, shown after the name
     * @return a builder with no command and no step
     * @throws NullPointerException if an argument is {@code null}
     * @throws IllegalArgumentException if an argument is empty or blank
     */
    public static Builder builder(String name, String version) {
        requireText(name, "name");
        requireText(version, "version");
        return new Builder(name, version);
    }

    /**
     * Runs the start steps, once for the life of this kernel. The other methods that run or list
     * commands do this themselves.
     *
     * @throws org.aristonis.diwan.contracts.error.DiwanException if a start step failed, now or
     *     earlier, or if a start step calls this
     * @throws Error the {@code Error} of a start step
     */
    @Override
    public void bootstrap() {
        dispatcher.bootstrap();
    }

    /**
     * Runs the command named by the first word, or the default command when there is no word. A
     * failure gives status 1 and one line in {@code errors}, and is not thrown.
     *
     * <p>The run is plain: it writes no colour and asks no question, also when it is made from
     * inside a run at a terminal. A question takes its default or fails.
     *
     * @param arguments the words of the command line, the command name first
     * @param output the writer for the result; flushed, never closed
     * @param errors the writer for the failure line, warnings and errors; may be {@code output}
     * @return the exit status from 0 to 255; 1 for any failure that the kernel reports
     * @throws NullPointerException if an argument or a word is {@code null}
     * @throws Error the {@code Error} of a start step, a command, a hook, a writer or a
     *     cleanup
     */
    @Override
    public int handle(List<String> arguments, PrintWriter output, PrintWriter errors) {
        return dispatcher.handle(arguments, output, errors);
    }

    /**
     * Runs one command from code. No line is written for a failure, and {@link #terminate} does
     * not follow this.
     *
     * <p>The run is plain: it writes no colour and asks no question, also when it is made from
     * inside a run at a terminal.
     *
     * @param command the exact name or alias of the command
     * @param arguments the words after the name
     * @param output the writer for the result; flushed, never closed
     * @param errors the writer for warnings and errors; may be {@code output}
     * @return the exit status of the command, from 0 to 255
     * @throws NullPointerException if an argument or a word is {@code null}
     * @throws org.aristonis.diwan.contracts.error.DiwanException if the start steps, the command,
     *     a hook or a flush fail, or the command cannot be run
     * @throws Error the {@code Error} of a start step, a command, a hook, a writer or a
     *     cleanup
     */
    @Override
    public int call(
            String command, List<String> arguments, PrintWriter output, PrintWriter errors) {
        return dispatcher.call(command, arguments, output, errors);
    }

    /**
     * Returns every name that runs a command, aliases and built-in names included, after the start
     * steps. A name that two different commands claim is left out.
     *
     * @return a new unmodifiable list in {@code String.compareTo} order
     * @throws org.aristonis.diwan.contracts.error.DiwanException if a start step fails
     * @throws Error the {@code Error} of a start step
     */
    @Override
    public List<String> commandNames() {
        return dispatcher.commandNames();
    }

    /**
     * Runs the end steps for the {@link #handle} run of this thread. It does nothing inside a
     * command, or when no such run is left to end.
     *
     * @param arguments the words given to {@code handle}, or {@code null} when it refused them
     * @param status the status of the run
     * @throws Error the {@code Error} of an end step
     */
    @Override
    public void terminate(List<String> arguments, int status) {
        dispatcher.terminate(arguments, status);
    }

    /**
     * Runs the command line like the form with two writers, at a terminal. This is the only form
     * with colour and questions: every other one writes plain text and never waits for a person.
     * The writers of the terminal are the writers of the run, and a command called with
     * {@code run.call} shares the terminal.
     *
     * <p>The two writers and the two colour answers are read from the terminal once each, before
     * the start steps. The terminal and its writers are never closed.
     *
     * <p>A terminal that fails never gives a default answer:
     *
     * <ul>
     *   <li>what {@code output}, {@code errors}, {@code isColorOutput} or {@code isColorErrors}
     *       throws passes out of this method unchanged: no start step runs, and
     *       {@link #terminate} then has no run to end;
     *   <li>when {@code isInteractive} or a read throws, or a read returns {@code null}, the
     *       command fails with status 1 and one line in the errors;
     *   <li>a read that reports an interruption fails the command and requests the stop of this
     *       run only;
     *   <li>an {@code Error} passes to the caller, after both writers are flushed.
     * </ul>
     *
     * @param arguments the words of the command line, the command name first
     * @param terminal the terminal of the run
     * @return the exit status from 0 to 255; 1 for any failure that the kernel reports
     * @throws NullPointerException if an argument, a word or a writer of {@code terminal} is
     *     {@code null}; no start step ran
     * @throws RuntimeException what {@code terminal} throws while its writers and colour are read
     * @throws Error the {@code Error} of a start step, a command, a hook, a writer or a
     *     cleanup
     */
    public int handle(List<String> arguments, Terminal terminal) {
        return dispatcher.handle(arguments, terminal);
    }

    /**
     * Asks every run of this kernel to stop: those that run now and every later one. The request
     * stays set, so a kernel that was stopped is not used again. Another kernel is not touched.
     *
     * <p>A command learns of it through {@link CommandRun#isStopRequested()},
     * {@link CommandRun#awaitStop} or {@link CommandRun#onStop}; no thread is interrupted, and
     * no question is asked or answered by a default after it. The cleanups of the live runs run
     * on the calling thread, unless another thread runs them already. Any thread may call this.
     *
     * @throws Error the first {@code Error} of a cleanup, after the others ran
     */
    public void requestStop() {
        dispatcher.requestStop();
    }

    /**
     * Returns the limit of nested command calls, the first command counted.
     *
     * <p>The key {@code console.max_call_depth} is read at bootstrap. Before that, and after a
     * bootstrap that refused a setting, this returns
     * {@value ConsoleKernel#DEFAULT_MAX_CALL_DEPTH}. It never starts a bootstrap.
     *
     * @return the limit in levels, at least 1
     */
    @Override
    public int maxCallDepth() {
        return settings.maxCallDepth();
    }

    /**
     * Returns how long the end of the process waits for a command that was asked to stop.
     *
     * <p>The key {@code console.stop_timeout}, a number of seconds, is read at bootstrap. Before
     * that, and after a bootstrap that refused a setting, this returns
     * {@link #DEFAULT_STOP_TIMEOUT}.
     *
     * @return the limit in whole seconds, never negative; {@link Duration#ZERO} means no wait
     */
    public Duration stopTimeout() {
        return settings.stopTimeout();
    }

    /**
     * Returns how many answers one question takes before it is given up.
     *
     * <p>The key {@code console.question_tries} is read at bootstrap. Before that, and after a
     * bootstrap that refused a setting, this returns {@value #DEFAULT_QUESTION_TRIES}.
     *
     * @return the number of answers, at least 1
     */
    public int questionTries() {
        return settings.questionTries();
    }

    // The four below are for ConsoleMain, which has to reach one run while it lasts.

    RunStop newRunStop() {
        return dispatcher.newRunStop();
    }

    void release(RunStop stop) {
        dispatcher.release(stop);
    }

    int handleStoppable(List<String> arguments, Terminal terminal, RunStop stop) {
        return dispatcher.handleStoppable(arguments, terminal, stop);
    }

    KernelStop stop() {
        return dispatcher.stop();
    }

    private static void requireText(String text, String what) {
        Objects.requireNonNull(text, what);
        if (text.chars().allMatch(Character::isWhitespace)) {
            throw new IllegalArgumentException(what + " must not be blank");
        }
    }

    /**
     * Collects the commands and steps of one kernel. Every method refuses {@code null} and returns
     * this builder.
     *
     * <p>Thread safety: not safe to share between threads. A kernel that was built does not change
     * when its builder does, and one builder can build more than one kernel.
     */
    public static final class Builder {

        private final String name;
        private final String version;
        private final List<Command> commands = new ArrayList<>();
        private final List<StartStep> startSteps = new ArrayList<>();
        private final List<EndStep> endSteps = new ArrayList<>();
        private final List<AroundStep> aroundSteps = new ArrayList<>();
        private String defaultCommand;
        private boolean hasBuiltIns = true;
        private Consumer<? super Throwable> receiver;
        // Makes the settings of one kernel, so that two kernels never share what they read.
        private Supplier<Settings> configuration = Settings::defaults;

        private Builder(String name, String version) {
            this.name = name;
            this.version = version;
        }

        /**
         * Adds commands after the earlier ones.
         *
         * <p>Two different commands that claim one name or alias can both be added: only that name
         * is refused when it is run. One command added twice counts once.
         *
         * @param commands the commands, in order; the array is copied
         * @return this builder
         * @throws NullPointerException if {@code commands} or one of them is {@code null}; then
         *     nothing is added
         */
        public Builder add(Command... commands) {
            Objects.requireNonNull(commands, "commands");
            return addAll(Arrays.asList(commands));
        }

        /**
         * Adds a list of commands after the earlier ones, like {@link #add}.
         *
         * @param commands the commands, in order; copied by this call
         * @return this builder
         * @throws NullPointerException if {@code commands} or one of them is {@code null}; then
         *     nothing is added
         */
        public Builder addAll(List<Command> commands) {
            List<Command> copy =
                    new ArrayList<>(Objects.requireNonNull(commands, "commands"));
            for (Command command : copy) {
                Objects.requireNonNull(command, "command");
            }
            this.commands.addAll(copy);
            return this;
        }

        /**
         * Names the command that an empty command line runs, in place of an earlier name. Without
         * this it is {@code list}.
         *
         * @param name the name or alias of the command
         * @return this builder
         * @throws NullPointerException if {@code name} is {@code null}
         */
        public Builder defaultCommand(String name) {
            this.defaultCommand = Objects.requireNonNull(name, "name");
            return this;
        }

        /**
         * Turns off the built-in commands, their dash names and the help and version flags. The
         * flags for quiet and verbose stay, and so do {@code -n} and {@code --no-interaction}.
         * The kernel then needs a {@link #defaultCommand}.
         *
         * @return this builder
         */
        public Builder withoutBuiltIns() {
            this.hasBuiltIns = false;
            return this;
        }

        /**
         * Reads the settings from a config file and the environment, in place of an earlier
         * {@code config} call. {@code ConsoleConfigFile} is the file of this package.
         *
         * <p>The keys, under the top key {@code console} of the file:
         *
         * <ul>
         *   <li>{@code console.max_call_depth}, levels of commands that call each other: at
         *       least 1, default {@value ConsoleKernel#DEFAULT_MAX_CALL_DEPTH};
         *   <li>{@code console.stop_timeout}, seconds a stop waits for a command: at least 0,
         *       where 0 means no wait, default 30;
         *   <li>{@code console.question_tries}, answers one question takes: at least 1, default
         *       {@value CommandKernel#DEFAULT_QUESTION_TRIES}.
         * </ul>
         *
         * <p>Nothing is read by this call or by {@link #build()}. The kernel reads at bootstrap,
         * before the start steps of the application. A value out of range or of a wrong form,
         * or a file with another top key, fails the bootstrap for good: a command-line run gives
         * status 1 and one line that names the key and not the value, and a call from code
         * throws. No default replaces a bad value.
         *
         * @param file the config file, whose top key is {@code console}
         * @param env the source the file reads its environment names from
         * @return this builder
         * @throws NullPointerException if an argument is {@code null}
         */
        public Builder config(ConfigFile file, ConfigSource env) {
            Objects.requireNonNull(file, "file");
            Objects.requireNonNull(env, "env");
            this.configuration = () -> Settings.of(file, env);
            return this;
        }

        /**
         * Reads the settings from the configuration of the application, in place of an earlier
         * {@code config} call.
         *
         * <p>The keys:
         *
         * <ul>
         *   <li>{@code console.max_call_depth}, levels of commands that call each other: at
         *       least 1, default {@value ConsoleKernel#DEFAULT_MAX_CALL_DEPTH};
         *   <li>{@code console.stop_timeout}, seconds a stop waits for a command: at least 0,
         *       where 0 means no wait, default 30;
         *   <li>{@code console.question_tries}, answers one question takes: at least 1, default
         *       {@value CommandKernel#DEFAULT_QUESTION_TRIES}.
         * </ul>
         *
         * <p>Nothing is read by this call or by {@link #build()}. The kernel reads at bootstrap,
         * before the start steps of the application. A value out of range or of a wrong form
         * fails the bootstrap for good: a command-line run gives status 1 and one line that
         * names the key and not the value, and a call from code throws. No default replaces a
         * bad value.
         *
         * @param config the source that holds the keys
         * @return this builder
         * @throws NullPointerException if {@code config} is {@code null}
         */
        public Builder config(ConfigSource config) {
            Objects.requireNonNull(config, "config");
            this.configuration = () -> Settings.of(config);
            return this;
        }

        /**
         * Adds a step that prepares the application before the first command.
         *
         * <p>The steps run once per kernel, in the order added. A step that throws, a checked
         * exception included, makes the kernel fail for good. A step must not call the kernel,
         * and must not wait for a thread that does.
         *
         * @param step the step
         * @return this builder
         * @throws NullPointerException if {@code step} is {@code null}
         */
        public Builder atBootstrap(StartStep step) {
            startSteps.add(Objects.requireNonNull(step, "step"));
            return this;
        }

        /**
         * Adds a step that ends a command-line run.
         *
         * <p>The steps run in the order added when {@link CommandKernel#terminate} is called, with
         * an unmodifiable copy of the words and the status. A step that throws an exception, a
         * checked one included, does not stop the later ones.
         *
         * @param step the step
         * @return this builder
         * @throws NullPointerException if {@code step} is {@code null}
         */
        public Builder atTerminate(EndStep step) {
            endSteps.add(Objects.requireNonNull(step, "step"));
            return this;
        }

        /**
         * Adds a hook around each command.
         *
         * <p>The hooks nest in the order added, the first one outside. {@link AroundStep} says
         * which runs they enclose and what a hook may do.
         *
         * @param step the hook
         * @return this builder
         * @throws NullPointerException if {@code step} is {@code null}
         */
        public Builder aroundCommand(AroundStep step) {
            aroundSteps.add(Objects.requireNonNull(step, "step"));
            return this;
        }

        /**
         * Sets the receiver of causes, in place of an earlier one. It gets each failure of a
         * command-line run and of an end step, to log it or report it. A call from code throws its
         * failure to the caller instead.
         *
         * <p>An {@code Error} is not handed over: it passes to the caller of
         * {@link CommandKernel#handle}. A failed start step arrives as a
         * {@code DiwanException}: the one it threw, or a wrapper with its exception as the cause.
         *
         * @param receiver the receiver; safe to call from every thread that runs commands
         * @return this builder
         * @throws NullPointerException if {@code receiver} is {@code null}
         */
        public Builder onFailure(Consumer<? super Throwable> receiver) {
            this.receiver = Objects.requireNonNull(receiver, "receiver");
            return this;
        }

        /**
         * Builds a kernel from what the builder holds now. No start step runs and no setting is
         * read yet.
         *
         * @return the new kernel
         * @throws DiwanConsoleBadDefinitionException if a name or alias of an added command
         *     starts with {@code console:}, if the built-ins are off and no default command was
         *     named, or if no command has the default name; a default name that two commands
         *     claim builds, and fails when it is run
         */
        public CommandKernel build() {
            // The built-in commands read the registry that holds them, so it is set afterwards.
            CommandRegistry[] made = new CommandRegistry[1];
            Screens screens = null;
            Map<String, Command> builtInNames = Collections.emptyMap();
            if (hasBuiltIns) {
                BuiltIns builtIns = new BuiltIns(name, version, () -> made[0]);
                screens = builtIns;
                builtInNames = builtIns.commandsByName();
            }
            made[0] = CommandRegistry.of(commands, builtInNames);
            Settings settings = configuration.get();
            List<StartStep> steps = new ArrayList<>();
            // First, so that no step of the application runs when a setting is wrong.
            steps.add(settings::load);
            steps.addAll(startSteps);
            CommandDispatcher dispatcher = new CommandDispatcher(
                    made[0],
                    defaultNameIn(made[0]),
                    screens,
                    steps,
                    endSteps,
                    aroundSteps,
                    receiver,
                    settings);
            return new CommandKernel(dispatcher, settings);
        }

        private String defaultNameIn(CommandRegistry registry) {
            if (defaultCommand == null && !hasBuiltIns) {
                throw new DiwanConsoleBadDefinitionException(
                        "", BadDefinitionReason.MISSING_DEFAULT_COMMAND);
            }
            String first =
                    defaultCommand == null ? CommandDispatcher.LIST_NAME : defaultCommand;
            if (!registry.names().contains(first) && !registry.contested().containsKey(first)) {
                throw new DiwanConsoleBadDefinitionException(
                        first, BadDefinitionReason.UNKNOWN_DEFAULT_COMMAND);
            }
            return first;
        }
    }
}
