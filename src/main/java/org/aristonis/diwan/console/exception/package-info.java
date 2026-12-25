// --- about start ---
// desc: Package doc: the exception classes of diwan-console, one per error code, and their
//   reasons.
// --- about end ---
/**
 * The exceptions that diwan-console throws, one final class for each
 * {@link org.aristonis.diwan.console.DiwanConsoleErrorCode}, and the reasons some of them carry.
 *
 * <p>Every class extends {@link org.aristonis.diwan.console.DiwanConsoleException}, so a client
 * can catch one class or the root. A class builds its own context map from the values its
 * constructor takes.
 */
package org.aristonis.diwan.console.exception;
