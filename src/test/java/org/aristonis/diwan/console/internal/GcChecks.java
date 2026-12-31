// --- about start ---
// desc: Test helper that checks an object can be collected.
// outline: GcChecks, assertCollected
// --- about end ---
package org.aristonis.diwan.console.internal;

import static org.junit.jupiter.api.Assertions.assertNull;

import java.lang.ref.WeakReference;
import java.util.concurrent.TimeUnit;

/**
 * Gives the tests one shared way to wait for the collector before they judge a reference.
 */
public final class GcChecks {

    private static final long GUARD_SECONDS = 10;

    private GcChecks() {
    }

    /**
     * Asserts that the collector clears a reference within a time limit, asking for a collection
     * until it does.
     *
     * @param reference the weak reference to the object that must not be held
     * @param message the failure message when the object is still held
     */
    public static void assertCollected(WeakReference<?> reference, String message) {
        long start = System.nanoTime();
        while (reference.get() != null
                && System.nanoTime() - start < TimeUnit.SECONDS.toNanos(GUARD_SECONDS)) {
            System.gc();
            Thread.yield();
        }
        assertNull(reference.get(), message);
    }
}
