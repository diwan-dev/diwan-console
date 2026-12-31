// --- about start ---
// desc: Package doc: the overview of diwan-console and its main types (commands, kernel, entry
//   point, styled output, questions, stop, settings).
// --- about end ---
/**
 * The main types of diwan-console, the types every user meets first: a command and its
 * definition, the body it runs, the kernel that runs commands by name, the entry point of an
 * application, styled output, questions, the levels of output, the error codes and the base
 * exception.
 *
 * <p>A {@link org.aristonis.diwan.console.Command} pairs a
 * {@link org.aristonis.diwan.console.CommandSpec}, which says what the command is called and
 * which inputs it takes, with a {@link org.aristonis.diwan.console.CommandBody}, the code of the
 * command. The body reads the values of its inputs from a
 * {@link org.aristonis.diwan.console.CommandRun}.
 *
 * <p>A {@link org.aristonis.diwan.console.CommandKernel} holds the commands of one application
 * and runs one by its name. The {@link org.aristonis.diwan.console.Verbosity} of a run says how
 * much it shows.
 *
 * <p>The {@code main} method of an application is one line,
 * {@code ConsoleMain.exit(kernel, args);}, where {@link org.aristonis.diwan.console.ConsoleMain}
 * runs the words at the terminal of the system and ends the process with the status of the run.
 *
 * <ul>
 *   <li>Styled output: {@link org.aristonis.diwan.console.CommandRun#styled} gives the
 *       {@link org.aristonis.diwan.console.StyledOutput} that writes status lines and tables, with
 *       colour only at a terminal that takes it.
 *   <li>Questions: {@link org.aristonis.diwan.console.CommandRun#ask} gives the
 *       {@link org.aristonis.diwan.console.Prompt} that asks the person at the terminal.
 *   <li>Stop: a command learns that it is asked to stop, by Ctrl+C under
 *       {@code ConsoleMain} or by
 *       {@link org.aristonis.diwan.console.CommandKernel#requestStop}, through
 *       {@link org.aristonis.diwan.console.CommandRun#isStopRequested},
 *       {@link org.aristonis.diwan.console.CommandRun#awaitStop} or
 *       {@link org.aristonis.diwan.console.CommandRun#onStop}.
 *   <li>Settings: {@link org.aristonis.diwan.console.config.ConsoleConfigFile} holds each setting
 *       and its default, and the builder of the kernel takes the configuration of the
 *       application.
 * </ul>
 *
 * <p>The other packages are:
 *
 * <ul>
 *   <li>{@code org.aristonis.diwan.console.input}: the arguments and options of a command and the
 *       types that read their typed words.
 *   <li>{@code org.aristonis.diwan.console.exception}: one exception class per error code.
 *   <li>{@code org.aristonis.diwan.console.terminal}: the terminal a run talks to, of the system,
 *       of the client or of a test.
 *   <li>{@code org.aristonis.diwan.console.config}: the config class of the package.
 *   <li>{@code org.aristonis.diwan.console.internal}: the code behind the types above, not
 *       exported.
 * </ul>
 */
package org.aristonis.diwan.console;
