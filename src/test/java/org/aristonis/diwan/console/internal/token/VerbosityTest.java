// --- about start ---
// desc: Tests the order of the verbosity levels, which comparisons between them rely on.
// outline: VerbosityTest
// --- about end ---
package org.aristonis.diwan.console.internal.token;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;

import org.aristonis.diwan.console.Verbosity;
import org.junit.jupiter.api.Test;

class VerbosityTest {

    @Test
    void theLevelsAreDeclaredFromLeastToMostShown() {
        Verbosity[] expected = {
            Verbosity.QUIET,
            Verbosity.NORMAL,
            Verbosity.VERBOSE,
            Verbosity.VERY_VERBOSE,
            Verbosity.DEBUG
        };

        assertArrayEquals(expected, Verbosity.values());
    }
}
