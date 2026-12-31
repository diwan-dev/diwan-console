// --- about start ---
// desc: The values of the inputs of one run, keyed by input.
// outline: InputValues (holds, valueOf)
// --- about end ---
package org.aristonis.diwan.console.internal.token;

import java.util.HashMap;
import java.util.Map;
import java.util.Objects;
import org.aristonis.diwan.console.input.Input;

/**
 * The values of the inputs of one run.
 *
 * <p>A copy of an input finds the value of the input it was made from. The class has no
 * {@code toString} of its own, so it never prints a value.
 *
 * <p>Thread safety: the map never changes after the constructor; a value is as safe as its
 * type.
 */
public final class InputValues {

    private final Map<Input<?>, Object> values;

    /**
     * Creates the values of one run from a copy of the map.
     *
     * @param values the value of each input of the command
     * @throws NullPointerException if {@code values} is {@code null}
     */
    public InputValues(Map<Input<?>, Object> values) {
        this.values = new HashMap<>(Objects.requireNonNull(values, "values"));
    }

    /**
     * Returns the value of an input.
     *
     * @param input the input
     * @return the value, or {@code null} when the input is not held
     */
    public Object valueOf(Input<?> input) {
        return values.get(input);
    }

    /**
     * Tells whether there is a value for an input.
     *
     * @param input the input
     * @return {@code true} when the input is held
     */
    public boolean holds(Input<?> input) {
        return values.containsKey(input);
    }
}
