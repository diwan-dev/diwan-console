// --- about start ---
// desc: An input typed by its name: a flag, with a default, optional or a list, with a short name
//   if wanted.
// outline: Option, flag, value, optional, list, description, shortName, isFlag
// --- about end ---
package org.aristonis.diwan.console.input;

import java.util.List;
import java.util.Optional;
import org.aristonis.diwan.console.exception.BadDefinitionReason;
import org.aristonis.diwan.console.exception.DiwanConsoleBadDefinitionException;
import org.aristonis.diwan.console.internal.text.Names;

/**
 * An input that the user types by its name, and that may always be left out.
 *
 * <p>A name starts with a lower-case ASCII letter and holds lower-case ASCII letters and digits in
 * parts joined by one dash. A short name is one ASCII letter or digit, and case counts. These
 * names are kept for the library and refused: {@code help}, {@code quiet}, {@code verbose},
 * {@code vv}, {@code vvv}, {@code no-interaction}, {@code ansi}, {@code no-ansi},
 * {@code version}, {@code silent} and {@code env}, and the short names {@code h}, {@code q},
 * {@code v}, {@code n} and {@code V}.
 *
 * <pre>{@code
 * Option<Boolean> force = Option.flag("force").shortName('f');
 * Option<Optional<Integer>> limit = Option.optional("limit", Values.integer())
 *         .description("The most rows to show");
 * }</pre>
 *
 * @param <T> the type of what is read for this option
 */
public final class Option<T> extends Input<T> {

    private static final ValueType<Boolean> FLAG_TYPE =
            Values.of("flag", text -> {
                throw new UnsupportedOperationException("a flag takes no value");
            });

    private final boolean flag;
    private final Character shortName;

    private Option(String name, ValueType<?> type, boolean list, Object defaultValue,
            boolean flag) {
        super(name, type, false, list, defaultValue);
        this.flag = flag;
        this.shortName = null;
    }

    private Option(Option<T> source, String description, Character shortName) {
        super(source, description);
        this.flag = source.flag;
        this.shortName = shortName;
    }

    /**
     * Makes an option that takes no value: it is typed or it is not.
     *
     * @param name the name of the option
     * @return the option, which reads as {@code true} when typed
     * @throws DiwanConsoleBadDefinitionException if {@code name} does not have the allowed form
     *     or is reserved
     * @throws NullPointerException if {@code name} is {@code null}
     */
    public static Option<Boolean> flag(String name) {
        requireOptionName(name, FLAG_TYPE);
        return new Option<Boolean>(name, FLAG_TYPE, false, null, true);
    }

    /**
     * Makes an option that has a default for when the user does not type it.
     *
     * <p>The default is fixed when the input is made. It is one object for every run and every
     * thread, so it must be immutable. Help shows it, so it is never a secret. For a type made by
     * {@link Values#choice} it has to be one of the offered constants. For any other type it may
     * be a value the user could not type; the type is not asked about it.
     *
     * @param <T> the type of the value
     * @param name the name of the option
     * @param type the type that reads the typed value
     * @param defaultValue the value when the option is not typed
     * @return the option
     * @throws DiwanConsoleBadDefinitionException if {@code name} does not have the allowed form
     *     or is reserved, or {@code defaultValue} is {@code null} or is not one of the constants
     *     of a choice
     * @throws NullPointerException if {@code name} or {@code type} is {@code null}
     */
    public static <T> Option<T> value(String name, ValueType<T> type, T defaultValue) {
        requireOptionName(name, type);
        requireDefault(name, type, defaultValue);
        return new Option<T>(name, type, false, defaultValue, false);
    }

    /**
     * Makes an option that may be left out; what is read is then empty.
     *
     * @param <T> the type of the value
     * @param name the name of the option
     * @param type the type that reads the typed value
     * @return the option
     * @throws DiwanConsoleBadDefinitionException if {@code name} does not have the allowed form
     *     or is reserved
     * @throws NullPointerException if an argument is {@code null}
     */
    public static <T> Option<Optional<T>> optional(String name, ValueType<T> type) {
        requireOptionName(name, type);
        return new Option<Optional<T>>(name, type, false, null, false);
    }

    /**
     * Makes an option that can be typed any number of times.
     *
     * @param <T> the type of one element
     * @param name the name of the option
     * @param type the type that reads each typed value
     * @return the option
     * @throws DiwanConsoleBadDefinitionException if {@code name} does not have the allowed form
     *     or is reserved
     * @throws NullPointerException if an argument is {@code null}
     */
    public static <T> Option<List<T>> list(String name, ValueType<T> type) {
        requireOptionName(name, type);
        return new Option<List<T>>(name, type, true, null, false);
    }

    /**
     * Returns a copy of this option with the given description.
     *
     * @param text the description; it replaces the one of this option
     * @return the copy, equal to this option, with the same short name
     * @throws NullPointerException if {@code text} is {@code null}
     */
    @Override
    public Option<T> description(String text) {
        return new Option<T>(this, text, shortName);
    }

    /**
     * Returns a copy of this option with the given short name.
     *
     * @param name the short name; it replaces the one of this option
     * @return the copy, equal to this option
     * @throws DiwanConsoleBadDefinitionException if {@code name} is not an ASCII letter or digit
     *     or is reserved
     */
    public Option<T> shortName(char name) {
        if (!Names.isShortName(name)) {
            throw new DiwanConsoleBadDefinitionException(
                    name(), BadDefinitionReason.BAD_SHORT_NAME);
        }
        if (ReservedOptions.isReserved(name)) {
            throw new DiwanConsoleBadDefinitionException(
                    name(), BadDefinitionReason.RESERVED_SHORT_NAME);
        }
        return new Option<T>(this, description(), name);
    }

    /**
     * Returns the short name of the option.
     *
     * @return the short name; empty when none was given
     */
    public Optional<Character> shortName() {
        return Optional.ofNullable(shortName);
    }

    /**
     * Tells whether the option takes no value.
     *
     * @return {@code true} only for an option made with {@link #flag}
     */
    public boolean isFlag() {
        return flag;
    }

    @Override
    String kind() {
        return "option";
    }

    private static void requireOptionName(String name, ValueType<?> type) {
        requireNameForm(name, type);
        if (ReservedOptions.isReserved(name)) {
            throw new DiwanConsoleBadDefinitionException(name, BadDefinitionReason.RESERVED_NAME);
        }
    }
}
