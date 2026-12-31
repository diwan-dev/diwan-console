// --- about start ---
// desc: The text of the list of commands: the title, then each command by the name that runs it.
// outline: ListScreen, print, collect, chosen, write, nameWidth, row, otherNames, padded,
//   withoutTrailingSpaces, Listing
// --- about end ---
package org.aristonis.diwan.console.internal.builtin;

import java.io.PrintWriter;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.TreeMap;
import org.aristonis.diwan.console.Command;
import org.aristonis.diwan.console.CommandSpec;
import org.aristonis.diwan.console.exception.DiwanConsoleUnknownCommandException;
import org.aristonis.diwan.console.exception.UnknownCommandReason;
import org.aristonis.diwan.console.internal.kernel.CommandRegistry;
import org.aristonis.diwan.console.internal.text.LineBreaks;

/**
 * Writes the commands of a kernel: those without a colon first, then one block for each word
 * before the colon.
 *
 * <p>No command code runs.
 */
final class ListScreen {

    private static final char GROUP_END = ':';
    private static final String COLUMN_GAP = "  ";

    private ListScreen() {
    }

    /**
     * Writes the list, or one block of it.
     *
     * @param registry the commands of the kernel
     * @param title the first line, the name and version of the application
     * @param block the only block to write; empty for every command
     * @param output the writer of results
     * @throws DiwanConsoleUnknownCommandException if the block has no command to show; nothing is
     *     written then
     */
    static void print(CommandRegistry registry, String title, Optional<String> block,
            PrintWriter output) {
        Listing all = collect(registry);
        write(registry, title, block.isPresent() ? chosen(all, block.get()) : all, output);
    }

    private static Listing collect(CommandRegistry registry) {
        Listing listing = new Listing(new TreeMap<>(), new TreeMap<>());
        for (Command command : registry.commands()) {
            Optional<String> shown = registry.shownName(command);
            if (command.spec().isHidden() || !shown.isPresent()) {
                continue;
            }
            String name = shown.get();
            int colon = name.indexOf(GROUP_END);
            Map<String, Command> rows = colon < 0 ? listing.plain
                    : listing.blocks.computeIfAbsent(
                            name.substring(0, colon), key -> new TreeMap<>());
            rows.put(name, command);
        }
        return listing;
    }

    private static Listing chosen(Listing all, String block) {
        Map<String, Command> asked = all.blocks.get(block);
        if (asked == null) {
            // The word is an argument, so the error does not hold it.
            throw new DiwanConsoleUnknownCommandException(
                    "", UnknownCommandReason.NO_SUCH_GROUP);
        }
        return new Listing(Collections.emptyMap(), Collections.singletonMap(block, asked));
    }

    private static void write(
            CommandRegistry registry, String title, Listing listing, PrintWriter output) {
        output.println(title);
        output.println();
        if (listing.plain.isEmpty() && listing.blocks.isEmpty()) {
            output.println("No commands.");
            return;
        }
        int width = nameWidth(listing);
        output.println("Commands:");
        List<String> runnable = registry.names();
        for (Map.Entry<String, Command> entry : listing.plain.entrySet()) {
            output.println(row(registry, runnable, entry, width));
        }
        for (Map.Entry<String, Map<String, Command>> group : listing.blocks.entrySet()) {
            output.println(" " + group.getKey());
            for (Map.Entry<String, Command> entry : group.getValue().entrySet()) {
                output.println(row(registry, runnable, entry, width));
            }
        }
    }

    private static int nameWidth(Listing listing) {
        int width = 0;
        for (String name : listing.plain.keySet()) {
            width = Math.max(width, name.length());
        }
        for (Map<String, Command> rows : listing.blocks.values()) {
            for (String name : rows.keySet()) {
                width = Math.max(width, name.length());
            }
        }
        return width;
    }

    private static String row(CommandRegistry registry, List<String> runnable,
            Map.Entry<String, Command> entry, int width) {
        String shown = entry.getKey();
        CommandSpec spec = entry.getValue().spec();
        List<String> others = otherNames(registry, runnable, entry.getValue(), shown);
        String text = LineBreaks.oneLine(spec.description());
        if (!others.isEmpty()) {
            text = "[" + String.join("|", others) + "] " + text;
        }
        return withoutTrailingSpaces("  " + padded(shown, width) + COLUMN_GAP + text);
    }

    private static List<String> otherNames(CommandRegistry registry, List<String> runnable,
            Command command, String shown) {
        List<String> declared = new ArrayList<>();
        declared.add(command.spec().name());
        declared.addAll(command.spec().aliases());
        List<String> others = new ArrayList<>();
        for (String name : declared) {
            // A built-in is registered under its own names, so a name of its spec may run
            // nothing or another command.
            if (!name.equals(shown) && runnable.contains(name) && registry.find(name) == command) {
                others.add(name);
            }
        }
        return others;
    }

    private static String padded(String name, int width) {
        StringBuilder padded = new StringBuilder(name);
        while (padded.length() < width) {
            padded.append(' ');
        }
        return padded.toString();
    }

    private static String withoutTrailingSpaces(String line) {
        int end = line.length();
        while (end > 0 && line.charAt(end - 1) == ' ') {
            end--;
        }
        return line.substring(0, end);
    }

    /** The shown commands by name: those without a colon, then those of each block. */
    private static final class Listing {

        private final Map<String, Command> plain;
        private final Map<String, Map<String, Command>> blocks;

        Listing(Map<String, Command> plain, Map<String, Map<String, Command>> blocks) {
            this.plain = plain;
            this.blocks = blocks;
        }
    }
}
