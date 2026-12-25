// --- about start ---
// desc: Tests ReservedOptions against the literal lists of reserved long and short names.
// outline: ReservedOptionsTest
// --- about end ---
package org.aristonis.diwan.console.input;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class ReservedOptionsTest {

    @ParameterizedTest
    @ValueSource(strings = {"help", "quiet", "verbose", "vv", "vvv", "no-interaction", "ansi",
            "no-ansi", "version", "silent", "env"})
    void reservesTheLongName(String name) {
        assertTrue(ReservedOptions.isReserved(new String(name)));
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "Help", "HELP", "helps", "hel", "vvvv", "interaction", "force",
            "h"})
    void leavesOtherLongNamesFree(String name) {
        assertFalse(ReservedOptions.isReserved(new String(name)));
    }

    @Test
    void reservesExactlyTheseShortNames() {
        List<Character> reserved = new ArrayList<>();
        for (char name = 0; name < 128; name++) {
            if (ReservedOptions.isReserved(name)) {
                reserved.add(name);
            }
        }

        assertEquals(List.of('V', 'h', 'n', 'q', 'v'), reserved);
    }
}
