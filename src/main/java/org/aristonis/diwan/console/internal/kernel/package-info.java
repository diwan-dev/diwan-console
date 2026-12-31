// --- about start ---
// desc: Package doc: how commands are found, started, stopped and reported, not exported.
// --- about end ---
/**
 * How the commands of a kernel are found by name, started and reported when they fail.
 *
 * <p>Each run started from outside a command gets a stop of its own, which the commands it calls
 * share. The stop, the questions and the look of the output are built in their own packages; this
 * one only hands them to a run.
 *
 * <p>The built-in commands and the texts they print do not belong here; they are reached through
 * {@code Screens}, which the package of the built-in commands implements.
 *
 * <p>This package is not exported and may change in any release.
 */
package org.aristonis.diwan.console.internal.kernel;
