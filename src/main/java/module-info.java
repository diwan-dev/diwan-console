// --- about start ---
// desc: Module descriptor: exports the console, input and exception packages and requires
//   diwan-contracts transitively.
// --- about end ---
/**
 * Diwan Console defines commands and reads their input.
 *
 * <p>The packages {@code org.aristonis.diwan.console},
 * {@code org.aristonis.diwan.console.input} and {@code org.aristonis.diwan.console.exception} are
 * exported. The packages under {@code org.aristonis.diwan.console.internal} are never exported.
 */
module org.aristonis.diwan.console {
    requires transitive org.aristonis.diwan.contracts;
    exports org.aristonis.diwan.console;
    exports org.aristonis.diwan.console.input;
    exports org.aristonis.diwan.console.exception;
}
