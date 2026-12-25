// --- about start ---
// desc: Module descriptor: requires diwan-contracts transitively. It exports no package until the
//   first type exists.
// --- about end ---
/**
 * Diwan Console runs commands by name, from the command line or from code.
 *
 * <p>The module has no type yet, so it exports no package. The root package
 * {@code org.aristonis.diwan.console} and the package
 * {@code org.aristonis.diwan.console.exception} are exported once each holds its first type.
 * The package {@code org.aristonis.diwan.console.internal} is never exported.
 */
module org.aristonis.diwan.console {
    requires transitive org.aristonis.diwan.contracts;
}
