// --- about start ---
// desc: Turns headers and rows into the lines of a table with plain ASCII borders.
// outline: TableText, lines, textRow, columnWidths, border, addRow, padded, repeat
// --- about end ---
package org.aristonis.diwan.console.internal.style;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Objects;
import org.aristonis.diwan.console.internal.text.Cleaning;

/**
 * Makes the lines of a table.
 */
public final class TableText {

    private TableText() {
    }

    /**
     * Makes the lines of a table. The headers, when there are any, stand between two borders
     * above the rows, and a last border ends the table. A row shorter than the table is filled
     * with empty cells, and a row longer than the headers adds columns. A {@code null} value, or
     * one whose {@code toString} gives {@code null}, is an empty cell. Each cell is cleaned as by
     * {@link Cleaning#lines}, and a line break in it makes its row taller. Nothing is wrapped or
     * cut.
     *
     * <p>Both lists and every row are copied before any value is asked for its text.
     *
     * @param headers the headers; empty for a table of rows alone
     * @param rows the rows
     * @return the lines of the table, or no line when there is no column; an unmodifiable list
     * @throws NullPointerException if {@code headers}, {@code rows} or a row is {@code null}
     */
    public static List<String> lines(List<String> headers, List<? extends List<?>> rows) {
        List<Object> headerValues = new ArrayList<>(Objects.requireNonNull(headers, "headers"));
        List<List<Object>> rowValues = new ArrayList<>();
        for (List<?> row : new ArrayList<>(Objects.requireNonNull(rows, "rows"))) {
            rowValues.add(new ArrayList<>(Objects.requireNonNull(row, "row")));
        }
        List<List<String>> head = textRow(headerValues);
        List<List<List<String>>> body = new ArrayList<>();
        for (List<Object> row : rowValues) {
            body.add(textRow(row));
        }
        int[] widths = columnWidths(head, body);
        if (widths.length == 0) {
            return Collections.emptyList();
        }
        String border = border(widths);
        List<String> lines = new ArrayList<>();
        lines.add(border);
        if (!head.isEmpty()) {
            addRow(lines, head, widths);
            // Headers without rows end here, at the border under them.
            if (!body.isEmpty()) {
                lines.add(border);
            }
        }
        for (List<List<String>> row : body) {
            addRow(lines, row, widths);
        }
        lines.add(border);
        return Collections.unmodifiableList(lines);
    }

    // A row is its cells, and a cell is its lines.
    private static List<List<String>> textRow(List<Object> values) {
        List<List<String>> cells = new ArrayList<>();
        for (Object value : values) {
            String text = value == null ? null : value.toString();
            cells.add(Cleaning.lines(text == null ? "" : text));
        }
        return cells;
    }

    private static int[] columnWidths(List<List<String>> head, List<List<List<String>>> body) {
        List<List<List<String>>> all = new ArrayList<>(body);
        all.add(head);
        int columns = 0;
        for (List<List<String>> row : all) {
            columns = Math.max(columns, row.size());
        }
        int[] widths = new int[columns];
        for (List<List<String>> row : all) {
            for (int column = 0; column < row.size(); column++) {
                for (String line : row.get(column)) {
                    widths[column] = Math.max(widths[column], CharacterWidth.of(line));
                }
            }
        }
        return widths;
    }

    private static String border(int[] widths) {
        StringBuilder border = new StringBuilder("+");
        for (int width : widths) {
            repeat(border, '-', width + 2);
            border.append('+');
        }
        return border.toString();
    }

    private static void addRow(List<String> lines, List<List<String>> cells, int[] widths) {
        int height = 1;
        for (List<String> cell : cells) {
            height = Math.max(height, cell.size());
        }
        for (int at = 0; at < height; at++) {
            StringBuilder line = new StringBuilder("|");
            for (int column = 0; column < widths.length; column++) {
                List<String> cell = column < cells.size()
                        ? cells.get(column) : Collections.emptyList();
                String text = at < cell.size() ? cell.get(at) : "";
                line.append(' ').append(padded(text, widths[column])).append(" |");
            }
            lines.add(line.toString());
        }
    }

    // Padded by columns, not by the length of the string.
    private static String padded(String text, int width) {
        StringBuilder padded = new StringBuilder(text);
        repeat(padded, ' ', width - CharacterWidth.of(text));
        return padded.toString();
    }

    private static void repeat(StringBuilder builder, char c, int times) {
        for (int i = 0; i < times; i++) {
            builder.append(c);
        }
    }
}
