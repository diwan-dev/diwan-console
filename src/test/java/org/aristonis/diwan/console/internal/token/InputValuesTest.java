// --- about start ---
// desc: Tests the values of one run: the copy of the map, lookup by input and no printed value.
// --- about end ---
package org.aristonis.diwan.console.internal.token;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.HashMap;
import java.util.Map;
import org.aristonis.diwan.console.input.Argument;
import org.aristonis.diwan.console.input.Input;
import org.aristonis.diwan.console.input.Values;
import org.junit.jupiter.api.Test;

class InputValuesTest {

    private final Argument<String> key = Argument.required("key", Values.text());

    @Test
    void aChangeToTheHandedMapIsNotSeen() {
        Map<Input<?>, Object> handed = new HashMap<>();
        handed.put(key, "first");
        InputValues values = new InputValues(handed);

        handed.clear();

        assertTrue(values.holds(key));
        assertEquals("first", values.valueOf(key));
    }

    @Test
    void aCopyOfAnInputFindsItsValue() {
        Map<Input<?>, Object> handed = new HashMap<>();
        handed.put(key, "first");

        InputValues values = new InputValues(handed);

        assertEquals("first", values.valueOf(key.description("d")));
    }

    @Test
    void anotherInputOfTheSameNameIsNotHeld() {
        Map<Input<?>, Object> handed = new HashMap<>();
        handed.put(key, "first");
        InputValues values = new InputValues(handed);
        Argument<String> other = Argument.required("key", Values.text());

        assertFalse(values.holds(other));
        assertNull(values.valueOf(other));
    }

    @Test
    void toStringShowsNoValue() {
        Map<Input<?>, Object> handed = new HashMap<>();
        handed.put(key, "zqxsecret");

        InputValues values = new InputValues(handed);

        assertEquals("zqxsecret", values.valueOf(key));
        assertFalse(values.toString().contains("zqxsecret"));
    }
}
