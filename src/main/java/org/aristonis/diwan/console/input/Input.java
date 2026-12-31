// --- about start ---
// desc: What a command takes, argument or option: name, description, value type, default and the
//   hidden key that makes every copy of one input the same map key.
// outline: Input, name, description, type, isRequired, isList, defaultValue, equals, hashCode,
//   toString, kind, requireNameForm, requireDefault
// --- about end ---
package org.aristonis.diwan.console.input;

import java.util.Objects;
import java.util.Optional;
import org.aristonis.diwan.console.exception.BadDefinitionReason;
import org.aristonis.diwan.console.exception.DiwanConsoleBadDefinitionException;
import org.aristonis.diwan.console.internal.text.Names;

/**
 * One thing a command takes from the typed words: an {@link Argument} or an {@link Option}.
 *
 * <p>An input is immutable and safe to share across threads, as far as its {@link ValueType} and
 * its default are. A method that changes something returns a new object and leaves this one as it
 * was.
 *
 * <p>Equality is identity of the definition, not of the text. Each factory call makes a new input,
 * and every copy made from it is {@linkplain #equals equal} to it with the same hash code, so a
 * value can be read with an older or a newer copy. Two inputs made by two factory calls are never
 * equal, also when they have the same name, type and default.
 *
 * @param <T> the type of what is read for this input
 */
public abstract class Input<T> {

    private final Object key;
    private final String name;
    private final String description;
    private final ValueType<?> type;
    private final boolean required;
    private final boolean list;
    private final Object defaultValue;

    Input(String name, ValueType<?> type, boolean required, boolean list, Object defaultValue) {
        this.key = new Object();
        this.name = name;
        this.description = "";
        this.type = type;
        this.required = required;
        this.list = list;
        this.defaultValue = defaultValue;
    }

    Input(Input<T> source, String description) {
        this.key = source.key;
        this.name = source.name;
        this.description = Objects.requireNonNull(description, "description");
        this.type = source.type;
        this.required = source.required;
        this.list = source.list;
        this.defaultValue = source.defaultValue;
    }

    /**
     * Returns the name of the input.
     *
     * @return the name, as given to the factory
     */
    public final String name() {
        return name;
    }

    /**
     * Returns the text that tells the user what the input is for.
     *
     * @return the description; empty when none was given
     */
    public final String description() {
        return description;
    }

    /**
     * Returns the type that reads one typed word of this input.
     *
     * <p>For an optional input and for a list it is the type of one element. A flag takes no
     * word; its type has the label {@code flag} and reads nothing.
     *
     * @return the value type
     */
    public final ValueType<?> type() {
        return type;
    }

    /**
     * Tells whether the user has to type this input.
     *
     * @return {@code true} only for an input made with {@link Argument#required}
     */
    public final boolean isRequired() {
        return required;
    }

    /**
     * Tells whether the input takes any number of values.
     *
     * @return {@code true} for a list input
     */
    public final boolean isList() {
        return list;
    }

    /**
     * Returns the default given when the input was made.
     *
     * @return the default itself, not a copy; empty unless the input was made with
     *     {@link Argument#value} or {@link Option#value}
     */
    public final Optional<Object> defaultValue() {
        return Optional.ofNullable(defaultValue);
    }

    /**
     * Returns a copy of this input with the given description.
     *
     * @param text the description; it replaces the one of this input
     * @return the copy, equal to this input
     * @throws NullPointerException if {@code text} is {@code null}
     */
    public abstract Input<T> description(String text);

    /**
     * Tells whether another object is this input or a copy of the same definition.
     *
     * @param other the object to compare with
     * @return {@code true} when both come from one factory call
     */
    @Override
    public final boolean equals(Object other) {
        return this == other || other instanceof Input<?> && ((Input<?>) other).key == key;
    }

    /**
     * Returns a hash code that every copy of one definition shares.
     *
     * @return the hash code
     */
    @Override
    public final int hashCode() {
        return key.hashCode();
    }

    /**
     * Returns the kind and the name, such as {@code argument days} or {@code option limit}.
     *
     * <p>The description and the default are left out, so that printing an input prints no value.
     *
     * @return the kind and the name
     */
    @Override
    public final String toString() {
        return kind() + " " + name;
    }

    abstract String kind();

    static void requireNameForm(String name, ValueType<?> type) {
        Objects.requireNonNull(name, "name");
        Objects.requireNonNull(type, "type");
        if (!Names.isInputName(name)) {
            throw new DiwanConsoleBadDefinitionException(name, BadDefinitionReason.BAD_NAME);
        }
    }

    static void requireDefault(String name, ValueType<?> type, Object defaultValue) {
        if (defaultValue == null) {
            throw new DiwanConsoleBadDefinitionException(name, BadDefinitionReason.NULL_DEFAULT);
        }
        if (!Values.isOffered(type, defaultValue)) {
            throw new DiwanConsoleBadDefinitionException(
                    name, BadDefinitionReason.DEFAULT_NOT_OFFERED);
        }
    }
}
