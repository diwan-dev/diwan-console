// --- about start ---
// desc: Reads the words typed after a command name into one value for each declared input, asking
//   for missing arguments when it can, or fails with one wrong-input error; not exported.
// outline: TokenReader, read, Walk
// --- about end ---
package org.aristonis.diwan.console.internal.token;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.aristonis.diwan.console.CommandSpec;
import org.aristonis.diwan.console.exception.DiwanConsoleWrongInputException;
import org.aristonis.diwan.console.exception.WrongInputReason;
import org.aristonis.diwan.console.input.Argument;
import org.aristonis.diwan.console.input.Input;
import org.aristonis.diwan.console.input.Option;
import org.aristonis.diwan.console.input.ValueType;

/**
 * Turns the words typed after a command name into the values of the command's inputs.
 *
 * <p>The words are read once, from left to right, and the first wrong one stops the reading. A
 * typed word is only looked up among the declared names, never matched against a name form or a
 * regular expression, so a word of any length is safe.
 */
public final class TokenReader {

    private TokenReader() {
    }

    /**
     * Reads the typed words against the inputs of a command.
     *
     * <p>Each value is read by the type of its input as the word is reached. Once every word is
     * accepted, the inputs that were not typed get their default, an empty {@link Optional},
     * {@code false} or an empty list. Lists are unmodifiable and keep the typed order.
     *
     * <p>Before the first {@code --}, a word that chooses a {@link
     * org.aristonis.diwan.console.Verbosity} level, {@code -n} and {@code --no-interaction} are
     * skipped, unless an option takes the next word as its value; then the value is refused like
     * any word that starts with a dash. A skipped word still counts in the positions that errors
     * report. The words for help and version are not skipped.
     *
     * <p>An {@link Error} thrown by a value type passes through. If a value type throws
     * {@link InterruptedException}, the interrupt flag of the thread is set again.
     *
     * @param spec the definition of the command
     * @param tokens the words after the command name; must not change during the call
     * @return the values, one for every input of the command
     * @throws DiwanConsoleWrongInputException if a word does not fit the inputs, a value type
     *     refuses a value, or a required input is missing
     * @throws NullPointerException if an argument or a word is {@code null}
     */
    public static InputValues read(CommandSpec spec, List<String> tokens) {
        return new Walk(spec, tokens, null).read();
    }

    /**
     * Reads the typed words like {@link #read(CommandSpec, List)} and asks for the required
     * arguments that were not typed. A runtime exception or error thrown by {@code answers}
     * passes through.
     *
     * <p>Questions start only after every word was accepted, and only when every missing input
     * is an argument with a question. They are asked in the declared order. When one gets no
     * answer, the error names every input that was missing, those already answered included.
     *
     * @param spec the definition of the command
     * @param tokens the words after the command name; must not change during the call
     * @param answers who is asked; {@code null} when nothing may be asked
     * @return the values, one for every input of the command
     * @throws DiwanConsoleWrongInputException if a word does not fit the inputs, a value type
     *     refuses a value, or a required input is missing and not answered
     * @throws NullPointerException if {@code spec}, {@code tokens} or a word is {@code null}
     */
    public static InputValues read(CommandSpec spec, List<String> tokens, Answers answers) {
        return new Walk(spec, tokens, answers).read();
    }

    /** The state of one reading; made for one call and never shared. */
    private static final class Walk {

        private static final String END_OF_OPTIONS = "--";
        private static final String DASH = "-";
        private static final char LOST = '\uFFFD';

        private final String command;
        private final List<Input<?>> declared;
        private final List<String> tokens;
        private final Answers answers;
        private final List<Argument<?>> arguments = new ArrayList<>();
        private final Map<String, Option<?>> longOptions = new HashMap<>();
        private final Map<Character, Option<?>> shortOptions = new HashMap<>();
        private final Map<Input<?>, Object> singles = new HashMap<>();
        private final Map<Input<?>, List<Object>> lists = new HashMap<>();

        // The count of words taken, which is also the 1-based position of the last one.
        private int position;
        private int nextArgument;
        private boolean optionsEnded;

        Walk(CommandSpec spec, List<String> tokens, Answers answers) {
            this.command = spec.name();
            this.declared = spec.inputs();
            this.tokens = tokens;
            this.answers = answers;
            for (Input<?> input : declared) {
                declare(input);
            }
        }

        private void declare(Input<?> input) {
            if (input instanceof Option<?> option) {
                longOptions.put(option.name(), option);
                option.shortName().ifPresent(name -> shortOptions.put(name, option));
            } else {
                arguments.add((Argument<?>) input);
            }
        }

        InputValues read() {
            while (position < tokens.size()) {
                accept(takeWord());
            }
            completeMissing();
            return new InputValues(filled());
        }

        private String takeWord() {
            String word = tokens.get(position);
            position++;
            if (word.indexOf(LOST) >= 0) {
                throw wrongWord(WrongInputReason.LOST_CHARACTER);
            }
            return word;
        }

        private void accept(String word) {
            if (!optionsEnded && word.equals(END_OF_OPTIONS)) {
                optionsEnded = true;
            } else if (optionsEnded || word.equals(DASH) || !word.startsWith(DASH)) {
                argument(word);
            } else if (!RunFlags.isRunWord(word)) {
                // A run word belongs to the run, not to the inputs. It is left out before the
                // short form is checked, which would refuse -vv as joined options.
                namedOption(word);
            }
        }

        private void namedOption(String word) {
            if (word.startsWith(END_OF_OPTIONS)) {
                longOption(word);
            } else {
                shortOption(word);
            }
        }

        private void argument(String word) {
            if (nextArgument == arguments.size()) {
                throw wrongWord(WrongInputReason.TOO_MANY_ARGUMENTS);
            }
            Argument<?> argument = arguments.get(nextArgument);
            if (!argument.isList()) {
                nextArgument++;
            }
            store(argument, word);
        }

        private void longOption(String word) {
            int equals = word.indexOf('=');
            int nameEnd = equals < 0 ? word.length() : equals;
            String name = word.substring(END_OF_OPTIONS.length(), nameEnd);
            String attached = equals < 0 ? null : word.substring(equals + 1);
            option(longOptions.get(name), attached);
        }

        private void shortOption(String word) {
            // Counted in chars, so a surrogate pair after the dash is more than one.
            if (word.length() > 2) {
                throw wrongWord(WrongInputReason.JOINED_SHORT_OPTIONS);
            }
            option(shortOptions.get(word.charAt(1)), null);
        }

        private void option(Option<?> option, String attached) {
            if (option == null) {
                throw wrongWord(WrongInputReason.UNKNOWN_OPTION);
            }
            if (!option.isList() && singles.containsKey(option)) {
                throw wrongInput(WrongInputReason.REPEATED, option, position);
            }
            if (!option.isFlag()) {
                store(option, attached != null ? attached : nextValue(option));
            } else if (attached == null) {
                singles.put(option, Boolean.TRUE);
            } else {
                throw wrongInput(WrongInputReason.VALUE_NOT_EXPECTED, option, position);
            }
        }

        private String nextValue(Option<?> option) {
            // A word of two dashes or more is never taken, so the option itself is at fault.
            if (position == tokens.size() || tokens.get(position).startsWith(END_OF_OPTIONS)) {
                throw wrongInput(WrongInputReason.VALUE_MISSING, option, position);
            }
            String word = takeWord();
            if (word.startsWith(DASH)) {
                throw wrongInput(WrongInputReason.VALUE_NEEDS_EQUALS, option, position);
            }
            return word;
        }

        private void store(Input<?> input, String text) {
            Object value = valueOf(input, text);
            if (input.isList()) {
                lists.computeIfAbsent(input, key -> new ArrayList<>()).add(value);
            } else {
                singles.put(input, value);
            }
        }

        private Object valueOf(Input<?> input, String text) {
            ValueType<?> type = input.type();
            Conversion conversion = Conversion.of(type, text);
            if (!conversion.isAccepted()) {
                throw badValue(input, type, conversion.causeType());
            }
            return conversion.value();
        }

        private void completeMissing() {
            List<Input<?>> missing = new ArrayList<>();
            for (Input<?> input : declared) {
                if (input.isRequired()
                        && !singles.containsKey(input)
                        && !lists.containsKey(input)) {
                    missing.add(input);
                }
            }
            if (!missing.isEmpty() && !isAnswered(missing)) {
                List<String> names = new ArrayList<>();
                for (Input<?> input : missing) {
                    names.add(input.name());
                }
                throw error(WrongInputReason.MISSING, names, 0, "", "");
            }
        }

        // All or none can be asked, so nobody types an answer for a run that fails anyway.
        private boolean isAnswered(List<Input<?>> missing) {
            if (answers == null || !missing.stream().allMatch(Walk::hasQuestion)) {
                return false;
            }
            for (Input<?> input : missing) {
                Object value = answers.answer((Argument<?>) input);
                if (value == null) {
                    return false;
                }
                singles.put(input, value);
            }
            return true;
        }

        private static boolean hasQuestion(Input<?> input) {
            return input instanceof Argument<?> argument
                    && argument.missingQuestion().isPresent();
        }

        private Map<Input<?>, Object> filled() {
            Map<Input<?>, Object> values = new HashMap<>();
            for (Input<?> input : declared) {
                values.put(input, finalValue(input));
            }
            return values;
        }

        private Object finalValue(Input<?> input) {
            if (input.isList()) {
                return Collections.unmodifiableList(
                        lists.getOrDefault(input, new ArrayList<>()));
            }
            if (input instanceof Option<?> option && option.isFlag()) {
                return singles.containsKey(input);
            }
            if (input.isRequired()) {
                return singles.get(input);
            }
            Optional<Object> fallback = input.defaultValue();
            if (fallback.isPresent()) {
                return singles.getOrDefault(input, fallback.get());
            }
            return Optional.ofNullable(singles.get(input));
        }

        private DiwanConsoleWrongInputException wrongWord(WrongInputReason reason) {
            return error(reason, Collections.emptyList(), position, "", "");
        }

        private DiwanConsoleWrongInputException wrongInput(
                WrongInputReason reason, Input<?> input, int at) {
            return error(reason, Collections.singletonList(input.name()), at, "", "");
        }

        private DiwanConsoleWrongInputException badValue(
                Input<?> input, ValueType<?> type, String causeType) {
            return error(
                    WrongInputReason.BAD_VALUE,
                    Collections.singletonList(input.name()),
                    position,
                    causeType,
                    Conversion.expectedOf(type));
        }

        private DiwanConsoleWrongInputException error(
                WrongInputReason reason,
                List<String> inputs,
                int at,
                String causeType,
                String expected) {
            return new DiwanConsoleWrongInputException(
                    command, inputs, reason, at, causeType, expected);
        }
    }
}
