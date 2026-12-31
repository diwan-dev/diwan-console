// --- about start ---
// desc: Tests the name forms: command names and aliases with groups, case and separators,
//   input names, short names, line ends, non-ASCII characters, null and a very long name.
// outline: NamesTest
// --- about end ---
package org.aristonis.diwan.console.internal.text;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class NamesTest {

    private static final char ARABIC_INDIC_FIVE = '\u0665';
    private static final char LETTER_E_ACUTE = '\u00E9';
    private static final int LONG_NAME_PARTS = 100_000;

    @Test
    void commandNameAcceptsGroupAndAction() {
        assertTrue(Names.isCommandName("users:prune"), "users:prune");
        assertTrue(Names.isCommandName("org.acme:install"), "org.acme:install");
    }

    @Test
    void commandNameAcceptsPlainNamesWithDotDashAndDigits() {
        assertTrue(Names.isCommandName("migrate"), "migrate");
        assertTrue(Names.isCommandName("kit.10"), "kit.10");
        assertTrue(Names.isCommandName("x1"), "x1");
        assertTrue(Names.isCommandName("make:queue-failed-table"), "make:queue-failed-table");
    }

    @Test
    void commandNameTreatsCaseAsPartOfTheName() {
        assertTrue(Names.isCommandName("Migrate"), "Migrate");
        assertTrue(Names.isCommandName("migrate"), "migrate");
    }

    @Test
    void commandNameRefusesColonWithoutGroupOrAction() {
        assertFalse(Names.isCommandName("a:"), "a:");
        assertFalse(Names.isCommandName(":a"), ":a");
        assertFalse(Names.isCommandName("a::b"), "a::b");
    }

    @Test
    void commandNameRefusesMoreThanOneColon() {
        assertFalse(Names.isCommandName("a:b:c"), "a:b:c");
    }

    @Test
    void commandNameRefusesSpace() {
        assertFalse(Names.isCommandName("a b"), "a b");
    }

    @Test
    void commandNameRefusesDotAtEdge() {
        assertFalse(Names.isCommandName(".a"), ".a");
        assertFalse(Names.isCommandName("a."), "a.");
    }

    @Test
    void commandNameRefusesTwoSeparatorsInARow() {
        assertFalse(Names.isCommandName("a..b"), "a..b");
        assertFalse(Names.isCommandName("a-_b"), "a-_b");
    }

    @Test
    void commandNameRefusesEmptyText() {
        assertFalse(Names.isCommandName(""), "empty text");
    }

    @Test
    void commandNameRefusesTrailingLineEnd() {
        assertFalse(Names.isCommandName("a\n"), "a with line feed");
        assertFalse(Names.isCommandName("a\r"), "a with carriage return");
    }

    @Test
    void commandNameRefusesArabicIndicDigitAndLetterWithAccent() {
        assertFalse(Names.isCommandName("x1" + ARABIC_INDIC_FIVE), "x1 with Arabic-Indic five");
        assertFalse(Names.isCommandName("caf" + LETTER_E_ACUTE), "caf with e acute");
    }

    @Test
    void commandNameOfHundredThousandPartsReturnsWithoutOverflow() {
        String name = "a.".repeat(LONG_NAME_PARTS - 1) + "a";

        boolean valid = Names.isCommandName(name);

        assertTrue(valid, "100,000 dotted parts");
    }

    @Test
    void commandNameRefusesNull() {
        assertThrows(NullPointerException.class, () -> Names.isCommandName(null));
    }

    @Test
    void inputNameAcceptsLowerCaseWordsJoinedByDash() {
        assertTrue(Names.isInputName("days"), "days");
        assertTrue(Names.isInputName("dry-run"), "dry-run");
        assertTrue(Names.isInputName("x1"), "x1");
    }

    @Test
    void inputNameRefusesUpperCase() {
        assertFalse(Names.isInputName("Days"), "Days");
    }

    @Test
    void inputNameRefusesStartWithDigit() {
        assertFalse(Names.isInputName("1x"), "1x");
    }

    @Test
    void inputNameRefusesDashAtEdgeOrTwiceInARow() {
        assertFalse(Names.isInputName("-a"), "-a");
        assertFalse(Names.isInputName("a-"), "a-");
        assertFalse(Names.isInputName("a--b"), "a--b");
    }

    @Test
    void inputNameRefusesUnderscore() {
        assertFalse(Names.isInputName("a_b"), "a_b");
    }

    @Test
    void inputNameRefusesEmptyText() {
        assertFalse(Names.isInputName(""), "empty text");
    }

    @Test
    void inputNameRefusesTrailingLineEnd() {
        assertFalse(Names.isInputName("days\n"), "days with line feed");
    }

    @Test
    void inputNameRefusesNull() {
        assertThrows(NullPointerException.class, () -> Names.isInputName(null));
    }

    @Test
    void shortNameAcceptsOneAsciiLetterOrDigit() {
        assertTrue(Names.isShortName('d'), "d");
        assertTrue(Names.isShortName('D'), "D");
        assertTrue(Names.isShortName('4'), "4");
    }

    @Test
    void shortNameRefusesDashSpaceLineFeedAndNonAsciiCharacters() {
        assertFalse(Names.isShortName('-'), "-");
        assertFalse(Names.isShortName(' '), "space");
        assertFalse(Names.isShortName('\n'), "line feed");
        assertFalse(Names.isShortName(LETTER_E_ACUTE), "e acute");
        assertFalse(Names.isShortName(ARABIC_INDIC_FIVE), "Arabic-Indic five");
    }
}
