// --- about start ---
// desc: Tests Dialog: without a terminal, the silenced copy and the end of the input that the
//   copies share.
// outline: DialogTest
// --- about end ---
package org.aristonis.diwan.console.internal.ask;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class DialogTest {

    @Test
    void noneHasNoTerminal() {
        assertNull(Dialog.none().terminal());
    }

    @Test
    void holdsItsTerminalAndAsksForTheTries() {
        FakeTerminal terminal = new FakeTerminal();

        Dialog dialog = Dialog.of(terminal, () -> 5);

        assertSame(terminal, dialog.terminal());
        assertEquals(5, dialog.tries());
    }

    @Test
    void aSilencedCopyHasNoTerminalAndSharesTheEndOfTheInput() {
        Dialog dialog = Dialog.of(new FakeTerminal(), () -> 3);
        Dialog silenced = dialog.silenced();

        assertNull(silenced.terminal());
        silenced.markEnded();

        assertTrue(dialog.isEnded());
    }

    @Test
    void nullArgumentsAreRefused() {
        assertThrows(NullPointerException.class, () -> Dialog.of(null, () -> 3));
        assertThrows(NullPointerException.class, () -> Dialog.of(new FakeTerminal(), null));
    }
}
