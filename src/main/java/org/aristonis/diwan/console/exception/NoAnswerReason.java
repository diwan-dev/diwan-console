// --- about start ---
// desc: The reasons a question can get no answer (code NO_ANSWER).
// outline: NoAnswerReason
// --- about end ---
package org.aristonis.diwan.console.exception;

/**
 * Why a command gets no answer to a question.
 *
 * <p>More reasons can be added, so a {@code switch} over this enum needs a default branch.
 */
public enum NoAnswerReason {

    /** Nobody can answer the run. */
    NOBODY,

    /** The input has no more lines. */
    END_OF_INPUT,

    /** The question was interrupted, or a stop was requested. */
    INTERRUPTED,

    /** Every allowed try got an answer that is not valid. */
    TRIES_USED
}
