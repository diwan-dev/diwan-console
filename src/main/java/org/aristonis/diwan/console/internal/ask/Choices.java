// --- about start ---
// desc: The choices of one question: checks their labels, shows them and matches an answer by
//   label or number, one or several split at commas; not exported.
// outline: Choices, of, offered, labelAt, menu, one, many
// --- about end ---
package org.aristonis.diwan.console.internal.ask;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.function.Function;
import org.aristonis.diwan.console.exception.BadDefinitionReason;
import org.aristonis.diwan.console.exception.DiwanConsoleBadDefinitionException;
import org.aristonis.diwan.console.internal.text.Cleaning;
import org.aristonis.diwan.console.internal.text.LineBreaks;

/**
 * A checked copy of the choices of one question with the labels as they are shown.
 *
 * @param <T> the type of a choice
 */
final class Choices<T> {

    private static final char COMMA = ',';

    private final String command;
    private final List<T> choices;
    private final List<String> labels;

    private Choices(String command, List<T> choices, List<String> labels) {
        this.command = command;
        this.choices = choices;
        this.labels = labels;
    }

    // The errors name the command: a question or a label can hold data.
    static <T> Choices<T> of(String command, List<T> choices,
            Function<? super T, String> label, boolean several) {
        // Copied before the label function runs, which could change the given list.
        List<T> copy = new ArrayList<>(Objects.requireNonNull(choices, "choices"));
        Objects.requireNonNull(label, "label");
        List<String> labels = new ArrayList<>();
        Set<String> seen = new HashSet<>();
        for (T choice : copy) {
            String text = Objects.requireNonNull(
                    label.apply(Objects.requireNonNull(choice, "choice")), "label of a choice");
            String shown = Cleaning.lines(text).get(0);
            if (LineBreaks.allLines(text).size() > 1
                    || shown.chars().allMatch(Character::isWhitespace)
                    || several && shown.indexOf(COMMA) >= 0
                    || !seen.add(shown)) {
                throw badDefinition(command, BadDefinitionReason.BAD_CHOICE_LIST);
            }
            labels.add(shown);
        }
        if (copy.isEmpty()) {
            throw badDefinition(command, BadDefinitionReason.BAD_CHOICE_LIST);
        }
        return new Choices<T>(command, copy, labels);
    }

    // The position of the default among the choices.
    int offered(T defaultValue) {
        int index = choices.indexOf(Objects.requireNonNull(defaultValue, "defaultValue"));
        if (index < 0) {
            throw badDefinition(command, BadDefinitionReason.DEFAULT_NOT_OFFERED);
        }
        return index;
    }

    T at(int index) {
        return choices.get(index);
    }

    String labelAt(int index) {
        return labels.get(index);
    }

    // The numbered list and the mark of the input line, to put after the question.
    String menu() {
        StringBuilder menu = new StringBuilder();
        for (int i = 0; i < labels.size(); i++) {
            menu.append("\n  ").append(i + 1).append(") ").append(labels.get(i));
        }
        return menu.append("\n> ").toString();
    }

    // Null when the answer is no choice.
    T one(String answer) {
        int index = indexOf(answer);
        return index < 0 ? null : choices.get(index);
    }

    // Null when a part is no choice; a choice typed twice is given once.
    List<T> many(String answer) {
        Set<Integer> indexes = new LinkedHashSet<>();
        for (String part : answer.split(String.valueOf(COMMA), -1)) {
            int index = indexOf(part);
            if (index < 0) {
                return null;
            }
            indexes.add(index);
        }
        List<T> chosen = new ArrayList<>();
        for (int index : indexes) {
            chosen.add(choices.get(index));
        }
        return Collections.unmodifiableList(chosen);
    }

    // The label first, so that a label made of digits means itself.
    private int indexOf(String answer) {
        int index = labels.indexOf(answer);
        return index >= 0 ? index : numbered(answer);
    }

    // Own reading, because the JDK parsers also take a sign and digits of other scripts.
    private int numbered(String answer) {
        long number = 0;
        for (int i = 0; i < answer.length(); i++) {
            char c = answer.charAt(i);
            if (c < '0' || c > '9') {
                return -1;
            }
            number = number * 10 + (c - '0');
            // Stops here, so a long row of digits cannot overflow.
            if (number > choices.size()) {
                return -1;
            }
        }
        return (int) number - 1;
    }

    private static DiwanConsoleBadDefinitionException badDefinition(
            String command, BadDefinitionReason reason) {
        return new DiwanConsoleBadDefinitionException(command, reason);
    }
}
