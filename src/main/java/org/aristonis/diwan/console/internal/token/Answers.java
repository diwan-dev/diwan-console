// --- about start ---
// desc: Who is asked for a required argument that was not typed; not exported.
// outline: Answers, answer
// --- about end ---
package org.aristonis.diwan.console.internal.token;

import org.aristonis.diwan.console.input.Argument;

/**
 * Gives the value of a required argument that was not typed.
 *
 * <p>The token reader declares it, so that reading words does not depend on how a question is
 * asked.
 */
@FunctionalInterface
public interface Answers {

    /**
     * Returns the value for a missing argument.
     *
     * <p>What it throws reaches the caller of the token reader unchanged.
     *
     * @param argument the missing argument, which has a question
     * @return the value, already read by the type of the argument; {@code null} when nobody can
     *     answer
     */
    Object answer(Argument<?> argument);
}
