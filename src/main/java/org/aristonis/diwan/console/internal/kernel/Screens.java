// --- about start ---
// desc: The two built-in texts a run can ask for by a flag: the help of a command and the
//   version line; not exported.
// outline: Screens (help, version)
// --- about end ---
package org.aristonis.diwan.console.internal.kernel;

import java.io.PrintWriter;
import org.aristonis.diwan.console.Command;

/**
 * The texts that a help or version flag prints instead of running the command.
 *
 * <p>The dispatcher asks for them through this interface, so that it does not depend on the code
 * that builds the texts.
 *
 * <p>Thread safety: one object serves every run of a kernel, from several threads at once.
 */
public interface Screens {

    /**
     * Prints the help of one command.
     *
     * @param command the command to describe
     * @param output the writer for the result; neither flushed nor closed here
     */
    void help(Command command, PrintWriter output);

    /**
     * Prints the version line.
     *
     * @param output the writer for the result; neither flushed nor closed here
     */
    void version(PrintWriter output);
}
