// --- about start ---
// desc: Package doc: the stop of a kernel and of its runs and the shutdown hook, not exported.
// --- about end ---
/**
 * How a stop is requested, waited for and cleaned up after, for one kernel and for each of its
 * outermost runs, and how the end of the process becomes such a request.
 *
 * <p>The package uses nothing else of the project. Which command calls make a run take part, and
 * who removes a run, is decided by its callers.
 *
 * <p>This package is not exported and may change in any release.
 */
package org.aristonis.diwan.console.internal.stop;
