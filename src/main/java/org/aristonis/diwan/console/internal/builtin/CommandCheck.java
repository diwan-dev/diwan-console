// --- about start ---
// desc: Finds the problems of the registered commands and prints them, without running one.
// outline: CommandCheck, print, Report, printClash, checkCommand, exampleProblem, isNameOf,
//   wordsOf, reasonOf, printCaseGroups, foldAscii
// --- about end ---
package org.aristonis.diwan.console.internal.builtin;

import java.io.PrintWriter;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;
import org.aristonis.diwan.console.Command;
import org.aristonis.diwan.console.CommandSpec;
import org.aristonis.diwan.console.exception.DiwanConsoleWrongInputException;
import org.aristonis.diwan.console.input.Input;
import org.aristonis.diwan.console.internal.kernel.CommandRegistry;
import org.aristonis.diwan.console.internal.text.LineBreaks;
import org.aristonis.diwan.console.internal.token.RunFlags;
import org.aristonis.diwan.console.internal.token.TokenReader;

/**
 * The work of the command that checks a registry.
 *
 * <p>No command body runs. Checking an example does run the readers of its value types.
 */
final class CommandCheck {

    private static final Pattern SPACES = Pattern.compile(" +");

    // A new kind of finding starts as a note, not an error: pipelines rely on status 0 after an
    // upgrade.
    private static final String ERROR = "ERROR  ";
    private static final String NOTE = "NOTE   ";
    private static final String CLAIMANT_INDENT = "         ";
    private static final int COLUMN_GAP = 2;

    private CommandCheck() {
    }

    /**
     * Prints every problem of the commands, the built-ins included, then one line that counts the
     * problems and the commands of the client.
     *
     * @param registry the commands to check
     * @param output where the lines go
     * @return the status: 1 with at least one error, else 0
     */
    static int print(CommandRegistry registry, PrintWriter output) {
        Report report = new Report(output);
        registry.contested().forEach((name, claimants) -> printClash(name, claimants, report));
        // The registry copies and sorts its names on each call, so they are read once here.
        Set<String> runnable = new HashSet<>(registry.names());
        for (Command command : registry.commands()) {
            checkCommand(registry, runnable, command, report);
        }
        printCaseGroups(registry, runnable, report);
        report.summary(registry.clientCommandCount());
        return report.errors == 0 ? 0 : 1;
    }

    private static void printClash(String name, List<Command> claimants, Report report) {
        report.error("name \"" + name + "\" is claimed by " + claimants.size() + " commands:");
        List<String> labels = new ArrayList<>();
        int width = 0;
        for (Command claimant : claimants) {
            String main = claimant.spec().name();
            String label = main.equals(name) ? main : main + " (alias)";
            labels.add(label);
            width = Math.max(width, label.length());
        }
        for (int i = 0; i < claimants.size(); i++) {
            String description = LineBreaks.oneLine(claimants.get(i).spec().description());
            StringBuilder line = new StringBuilder(CLAIMANT_INDENT).append(labels.get(i));
            // No padding without a text, so that a line never ends in spaces.
            if (!description.isEmpty()) {
                for (int gap = labels.get(i).length(); gap < width + COLUMN_GAP; gap++) {
                    line.append(' ');
                }
                line.append(description);
            }
            report.output.println(line);
        }
    }

    private static void checkCommand(
            CommandRegistry registry, Set<String> runnable, Command command, Report report) {
        CommandSpec spec = command.spec();
        for (String example : spec.examples()) {
            String problem = exampleProblem(registry, runnable, command, example);
            if (!problem.isEmpty()) {
                report.error(spec.name() + ": example \"" + LineBreaks.oneLine(example)
                        + "\" does not work: " + LineBreaks.oneLine(problem));
            }
        }
        if (spec.description().isEmpty()) {
            report.note(spec.name() + ": no description");
        }
        for (Input<?> input : spec.inputs()) {
            if (input.description().isEmpty()) {
                report.note(spec.name() + ": input " + input.name() + " has no description");
            }
        }
    }

    // Returns the empty text when the example works or cannot be judged.
    private static String exampleProblem(CommandRegistry registry, Set<String> runnable,
            Command command, String example) {
        // Quoting belongs to the shell, so a split at spaces would give other words than it does.
        if (example.indexOf('"') >= 0 || example.indexOf('\'') >= 0) {
            return "";
        }
        List<String> words = wordsOf(example);
        if (!isNameOf(registry, runnable, command, words.get(0))) {
            return "it does not start with a name of the command";
        }
        List<String> typed = words.subList(1, words.size());
        RunFlags flags = RunFlags.of(typed);
        if (flags.isHelp() || flags.isVersion()) {
            return "";
        }
        try {
            // A person could be asked there, so an example may leave such an argument out.
            // The values are dropped, so any object answers.
            TokenReader.read(command.spec(), typed, argument -> Boolean.TRUE);
            return "";
        } catch (DiwanConsoleWrongInputException refused) {
            return reasonOf(refused);
        } catch (Exception failure) {
            // A value type can throw a checked exception that no signature declares. Its text
            // may hold the word, so it is not printed.
            if (failure instanceof InterruptedException) {
                Thread.currentThread().interrupt();
            }
            return "a value type failed";
        }
    }

    // A contested name counts too: the clash has its own error.
    private static boolean isNameOf(
            CommandRegistry registry, Set<String> runnable, Command command, String word) {
        if (registry.contested()
                .getOrDefault(word, Collections.<Command>emptyList())
                .contains(command)) {
            return true;
        }
        return runnable.contains(word) && registry.find(word) == command;
    }

    // Only the space separates words; a tab or a line break stays part of one.
    private static List<String> wordsOf(String example) {
        int start = 0;
        while (start < example.length() && example.charAt(start) == ' ') {
            start++;
        }
        return Arrays.asList(SPACES.split(example.substring(start)));
    }

    private static String reasonOf(DiwanConsoleWrongInputException refused) {
        String codePrefix = refused.errorCode().code() + ": ";
        return refused.getMessage().substring(codePrefix.length());
    }

    private static void printCaseGroups(
            CommandRegistry registry, Set<String> runnable, Report report) {
        List<String> names = new ArrayList<>(runnable);
        names.addAll(registry.contested().keySet());
        Collections.sort(names);
        Map<String, List<String>> groups = new LinkedHashMap<>();
        for (String name : names) {
            groups.computeIfAbsent(foldAscii(name), key -> new ArrayList<>()).add(name);
        }
        for (List<String> group : groups.values()) {
            int last = group.size() - 1;
            if (last > 0) {
                report.note("names " + String.join(", ", group.subList(0, last)) + " and "
                        + group.get(last) + " differ only in letter case");
            }
        }
    }

    // ASCII only: names are ASCII, and no locale may change what counts as the same letter.
    private static String foldAscii(String name) {
        char[] chars = name.toCharArray();
        for (int i = 0; i < chars.length; i++) {
            if (chars[i] >= 'A' && chars[i] <= 'Z') {
                chars[i] = (char) (chars[i] - 'A' + 'a');
            }
        }
        return new String(chars);
    }

    /** The lines of one check and their counts. */
    private static final class Report {

        private final PrintWriter output;
        private int errors;
        private int notes;

        Report(PrintWriter output) {
            this.output = output;
        }

        void error(String text) {
            errors++;
            output.println(ERROR + text);
        }

        void note(String text) {
            notes++;
            output.println(NOTE + text);
        }

        void summary(int commands) {
            List<String> found = new ArrayList<>();
            if (errors > 0) {
                found.add(counted(errors, "error"));
            }
            if (notes > 0) {
                found.add(counted(notes, "note"));
            }
            String what = found.isEmpty() ? "No problems" : String.join(", ", found);
            output.println(what + " in " + counted(commands, "command") + ".");
        }

        private static String counted(int count, String word) {
            return count + " " + word + (count == 1 ? "" : "s");
        }
    }
}
