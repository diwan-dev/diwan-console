// --- about start ---
// desc: Package doc: the main types of diwan-console (commands, kernel, verbosity, error codes,
//   base exception).
// --- about end ---
/**
 * The main types of diwan-console, the types every user meets first: a command and its
 * definition, the body it runs, the kernel that runs commands by name, the levels of output, the
 * error codes and the base exception.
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
 * <p>The other packages are:
 *
 * <ul>
 *   <li>{@code org.aristonis.diwan.console.input}: the arguments and options of a command and the
 *       types that read their typed words.
 *   <li>{@code org.aristonis.diwan.console.exception}: one exception class per error code.
 *   <li>{@code org.aristonis.diwan.console.internal}: the code behind the types above, not
 *       exported.
 * </ul>
 */
package org.aristonis.diwan.console;
