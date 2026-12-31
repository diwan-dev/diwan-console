// --- about start ---
// desc: Module descriptor: exports the console, input, exception, terminal and config packages,
//   requires diwan-contracts transitively and java.logging.
// --- about end ---
/**
 * Diwan Console defines commands, reads their input and runs them by name.
 *
 * <p>The packages {@code org.aristonis.diwan.console},
 * {@code org.aristonis.diwan.console.input}, {@code org.aristonis.diwan.console.exception},
 * {@code org.aristonis.diwan.console.terminal} and {@code org.aristonis.diwan.console.config} are
 * exported. The packages under {@code org.aristonis.diwan.console.internal} are never exported.
 *
 * <p>{@code java.logging} is required to log a failure that cannot be handed to the caller. No
 * exported type shows it, so the requirement is not transitive.
 */
module org.aristonis.diwan.console {
    requires java.logging;
    requires transitive org.aristonis.diwan.contracts;
    exports org.aristonis.diwan.console;
    exports org.aristonis.diwan.console.input;
    exports org.aristonis.diwan.console.exception;
    exports org.aristonis.diwan.console.terminal;
    exports org.aristonis.diwan.console.config;
}
