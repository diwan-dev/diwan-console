// --- about start ---
// desc: The text of the help of one command, with the defaults that can be typed back.
// outline: HelpScreen, print, usage, explanation, wordsOf, defaultText, typedForm, keepInterrupt,
//   rows, textLines, section
// --- about end ---
package org.aristonis.diwan.console.internal.builtin;

import java.io.PrintWriter;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import org.aristonis.diwan.console.CommandSpec;
import org.aristonis.diwan.console.input.Argument;
import org.aristonis.diwan.console.input.Input;
import org.aristonis.diwan.console.input.Option;
import org.aristonis.diwan.console.input.ValueType;
import org.aristonis.diwan.console.internal.text.LineBreaks;

/**
 * Writes how to use one command. A section with nothing to say is left out.
 *
 * <p>No command code runs. The value types of the command are asked for their words and read
 * back its defaults.
 */
final class HelpScreen {

    private static final String INDENT = "  ";

    private HelpScreen() {
    }

    /**
     * Writes the help of a command.
     *
     * @param spec the data of the command
     * @param output the writer of results
     */
    static void print(CommandSpec spec, PrintWriter output) {
        List<String> argumentNames = new ArrayList<>();
        List<String> argumentTexts = new ArrayList<>();
        List<String> optionNames = new ArrayList<>();
        List<String> optionTexts = new ArrayList<>();
        for (Input<?> input : spec.inputs()) {
            if (input instanceof Argument) {
                argumentNames.add(input.name());
                argumentTexts.add(explanation(input));
            } else {
                Option<?> option = (Option<?>) input;
                Optional<Character> shortName = option.shortName();
                String prefix = shortName.isPresent() ? "-" + shortName.get() + ", " : "    ";
                String value = option.isFlag()
                        ? "" : "=" + option.name().toUpperCase(Locale.ROOT);
                optionNames.add(prefix + "--" + option.name() + value);
                optionTexts.add(explanation(option));
            }
        }
        List<String> examples = new ArrayList<>();
        for (String example : spec.examples()) {
            examples.addAll(textLines(LineBreaks.oneLine(example)));
        }
        List<String> screen = new ArrayList<>();
        section(screen, "Description:", textLines(spec.description()));
        section(screen, "Usage:", Arrays.asList(usage(spec)));
        section(screen, "Arguments:", rows(argumentNames, argumentTexts));
        section(screen, "Options:", rows(optionNames, optionTexts));
        section(screen, "Aliases:", spec.aliases());
        section(screen, "Examples:", examples);
        section(screen, "Help:", textLines(spec.help()));
        for (String line : screen) {
            output.println(line);
        }
    }

    private static String usage(CommandSpec spec) {
        boolean hasOptions = false;
        StringBuilder arguments = new StringBuilder();
        for (Input<?> input : spec.inputs()) {
            if (input instanceof Option) {
                hasOptions = true;
                continue;
            }
            String word = "<" + input.name() + ">" + (input.isList() ? "..." : "");
            arguments.append(' ').append(input.isRequired() ? word : "[" + word + "]");
        }
        String options = "";
        if (hasOptions) {
            options = arguments.length() == 0 ? " [options]" : " [options] [--]";
        }
        return spec.name() + options + arguments;
    }

    private static String explanation(Input<?> input) {
        List<String> parts = new ArrayList<>();
        String description = LineBreaks.oneLine(input.description());
        if (!description.isEmpty()) {
            parts.add(description);
        }
        List<String> words = wordsOf(input.type());
        if (!words.isEmpty()) {
            parts.add("One of: " + String.join(", ", words));
        }
        if (input instanceof Option && input.isList()) {
            parts.add("(can be given more than once)");
        }
        Object value = input.defaultValue().orElse(null);
        if (value != null) {
            String text = defaultText(input.type(), words, value);
            if (text != null) {
                parts.add("[default: " + text + "]");
            }
        }
        return String.join(" ", parts);
    }

    private static List<String> wordsOf(ValueType<?> type) {
        try {
            return new ArrayList<>(type.words());
        } catch (Exception failure) {
            // Help must still print, so a type of the client that fails here counts as one
            // without words. Its message is not shown, because it may hold a value.
            keepInterrupt(failure);
            return new ArrayList<>();
        }
    }

    // Null when the default has no form that the input reads back to an equal value.
    private static String defaultText(ValueType<?> type, List<String> words, Object value) {
        try {
            String text = typedForm(type, words, value);
            return text != null && text.isEmpty() ? "\"\"" : text;
        } catch (Exception failure) {
            // Help must still print, so a failing read, toString or equals of the client only
            // loses this default. Its message is not shown, because it may hold the value.
            keepInterrupt(failure);
            return null;
        }
    }

    private static String typedForm(ValueType<?> type, List<String> words, Object value)
            throws Exception {
        if (words.isEmpty()) {
            String text = String.valueOf(value);
            return text != null && value.equals(type.read(text)) ? text : null;
        }
        for (String word : words) {
            if (value.equals(type.read(word))) {
                return word;
            }
        }
        return null;
    }

    private static void keepInterrupt(Exception failure) {
        if (failure instanceof InterruptedException) {
            Thread.currentThread().interrupt();
        }
    }

    private static List<String> rows(List<String> names, List<String> texts) {
        int width = 0;
        for (String name : names) {
            width = Math.max(width, name.length());
        }
        List<String> rows = new ArrayList<>();
        for (int i = 0; i < names.size(); i++) {
            StringBuilder row = new StringBuilder(names.get(i));
            if (!texts.get(i).isEmpty()) {
                while (row.length() < width) {
                    row.append(' ');
                }
                row.append(INDENT).append(texts.get(i));
            }
            while (row.charAt(row.length() - 1) == ' ') {
                row.setLength(row.length() - 1);
            }
            rows.add(row.toString());
        }
        return rows;
    }

    private static List<String> textLines(String text) {
        if (text.trim().isEmpty()) {
            return new ArrayList<>();
        }
        return LineBreaks.lines(text);
    }

    private static void section(List<String> screen, String heading, List<String> lines) {
        if (lines.isEmpty()) {
            return;
        }
        if (!screen.isEmpty()) {
            screen.add("");
        }
        screen.add(heading);
        for (String line : lines) {
            screen.add(line.isEmpty() ? "" : INDENT + line);
        }
    }
}
