// --- about start ---
// desc: Tests the exact lines of a table made from headers and rows.
// outline: TableTextTest, assertTable, row
// --- about end ---
package org.aristonis.diwan.console.internal.style;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import org.junit.jupiter.api.Test;

class TableTextTest {

    private static void assertTable(List<String> headers, List<? extends List<?>> rows,
            String... lines) {
        assertEquals(Arrays.asList(lines), TableText.lines(headers, rows));
    }

    private static List<Object> row(Object... cells) {
        return new ArrayList<>(Arrays.asList(cells));
    }

    @Test
    void theColumnsLineUp() {
        assertTable(Arrays.asList("ID", "Name"),
                Arrays.asList(row("1", "Ada"), row("2", "Linus")),
                "+----+-------+",
                "| ID | Name  |",
                "+----+-------+",
                "| 1  | Ada   |",
                "| 2  | Linus |",
                "+----+-------+");
    }

    @Test
    void headersWithoutRowsGiveThreeLines() {
        assertTable(Arrays.asList("ID", "Name"), Collections.emptyList(),
                "+----+------+",
                "| ID | Name |",
                "+----+------+");
    }

    @Test
    void rowsWithoutHeadersStandBetweenTwoBorders() {
        assertTable(Collections.emptyList(), Arrays.asList(row("1", "Ada"), row("2")),
                "+---+-----+",
                "| 1 | Ada |",
                "| 2 |     |",
                "+---+-----+");
    }

    @Test
    void aShortRowIsFilledWithEmptyCells() {
        assertTable(Arrays.asList("A", "B"), Arrays.asList(row("1"), row()),
                "+---+---+",
                "| A | B |",
                "+---+---+",
                "| 1 |   |",
                "|   |   |",
                "+---+---+");
    }

    @Test
    void aRowLongerThanTheHeadersAddsColumns() {
        assertTable(Arrays.asList("A"), Arrays.asList(row("1", "xx")),
                "+---+----+",
                "| A |    |",
                "+---+----+",
                "| 1 | xx |",
                "+---+----+");
    }

    @Test
    void aNullValueIsEmptyAndAnyOtherValueIsItsText() {
        Object noText = new Object() {
            @Override
            public String toString() {
                return null;
            }
        };

        assertTable(Arrays.asList("A", null), Arrays.asList(row(null, noText), row(42, "x")),
                "+----+---+",
                "| A  |   |",
                "+----+---+",
                "|    |   |",
                "| 42 | x |",
                "+----+---+");
    }

    @Test
    void aLineBreakMakesTheRowTaller() {
        assertTable(Arrays.asList("ID", "Name"),
                Arrays.asList(row("1", "a\nbb"), row("2", "c\n")),
                "+----+------+",
                "| ID | Name |",
                "+----+------+",
                "| 1  | a    |",
                "|    | bb   |",
                "| 2  | c    |",
                "|    |      |",
                "+----+------+");
    }

    @Test
    void aHeaderWithALineBreakIsTaller() {
        assertTable(Arrays.asList("first\nname"), Collections.emptyList(),
                "+-------+",
                "| first |",
                "| name  |",
                "+-------+");
    }

    @Test
    void wideAndZeroWidthCharactersKeepTheBordersInPlace() {
        assertTable(Arrays.asList("Name", "Mood"),
                Arrays.asList(row("\u65E5\u672C", "\uD83D\uDE00"),
                        row("\u0645\u064E\u0631\u0652\u062D\u064E\u0628\u064B\u0627", "ok")),
                "+-------+------+",
                "| Name  | Mood |",
                "+-------+------+",
                "| \u65E5\u672C  | \uD83D\uDE00   |",
                "| \u0645\u064E\u0631\u0652\u062D\u064E\u0628\u064B\u0627 | ok   |",
                "+-------+------+");
    }

    @Test
    void headersAndCellsAreCleaned() {
        assertTable(Arrays.asList("a\u001B\u202E\u200Db"), Arrays.asList(row("c\td")),
                "+-----+",
                "| a\u200Db  |",
                "+-----+",
                "| c d |",
                "+-----+");
    }

    @Test
    void nothingToShowGivesNoLine() {
        assertTable(Collections.emptyList(), Collections.emptyList());
        assertTable(Collections.emptyList(), Arrays.asList(row(), row()));
    }

    @Test
    void theListsAreCopiedBeforeAnyValueIsAskedForItsText() {
        List<String> headers = new ArrayList<>(Arrays.asList("A"));
        List<List<Object>> rows = new ArrayList<>();
        List<Object> second = row("2");
        Object changesTheLists = new Object() {
            @Override
            public String toString() {
                headers.add("added");
                second.set(0, "changed");
                rows.clear();
                return "1";
            }
        };
        rows.add(row(changesTheLists));
        rows.add(second);

        assertTable(headers, rows,
                "+---+",
                "| A |",
                "+---+",
                "| 1 |",
                "| 2 |",
                "+---+");
    }

    @Test
    void theLinesCannotBeChanged() {
        List<String> lines = TableText.lines(Arrays.asList("A"), Collections.emptyList());

        assertThrows(UnsupportedOperationException.class, () -> lines.set(0, "x"));
    }

    @Test
    void nullListsAndANullRowAreRefused() {
        List<String> headers = Arrays.asList("A");

        assertThrows(NullPointerException.class,
                () -> TableText.lines(null, Collections.emptyList()));
        assertThrows(NullPointerException.class, () -> TableText.lines(headers, null));
        assertThrows(NullPointerException.class,
                () -> TableText.lines(headers, Collections.singletonList((List<?>) null)));
    }
}
