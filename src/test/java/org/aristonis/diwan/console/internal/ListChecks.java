// --- about start ---
// desc: Test helper that checks a returned list refuses every way to change it.
// outline: ListChecks, assertRefusesEveryChange
// --- about end ---
package org.aristonis.diwan.console.internal;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.ListIterator;

/**
 * Gives the tests one shared proof that a list is read only.
 */
public final class ListChecks {

    private ListChecks() {
    }

    /**
     * Asserts that every change to a list is refused and leaves its content as it was. The changes
     * that need an element of the list are skipped when the list is empty.
     *
     * @param <E> the type of the elements
     * @param list the list to check
     * @param element the element used in the changes; it need not be in the list
     */
    public static <E> void assertRefusesEveryChange(List<E> list, E element) {
        List<E> before = new ArrayList<>(list);
        Class<UnsupportedOperationException> refused = UnsupportedOperationException.class;

        assertThrows(refused, () -> list.add(element));
        assertThrows(refused, () -> list.add(0, element));
        assertThrows(refused, () -> list.remove((Object) element));
        assertThrows(refused, () -> list.sort(null));
        assertThrows(refused, list::clear);
        if (!before.isEmpty()) {
            assertThrows(refused, () -> list.remove(0));
            assertThrows(refused, () -> list.set(0, element));
            Iterator<E> iterator = list.iterator();
            iterator.next();
            assertThrows(refused, iterator::remove);
            ListIterator<E> listIterator = list.listIterator();
            listIterator.next();
            assertThrows(refused, () -> listIterator.set(element));
        }

        assertEquals(before, list);
    }
}
