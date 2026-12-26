// --- about start ---
// desc: Tests ColorRule: the order of the variables, the empty ones and the signs of a capable
//   terminal.
// outline: ColorRuleTest
// --- about end ---
package org.aristonis.diwan.console.terminal;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class ColorRuleTest {

    private static boolean onTerminal(Map<String, String> environment) {
        return ColorRule.takesColor(environment::get, true);
    }

    private static boolean withoutTerminal(Map<String, String> environment) {
        return ColorRule.takesColor(environment::get, false);
    }

    @Test
    void noColorWinsOverForceColor() {
        assertFalse(onTerminal(Map.of("NO_COLOR", "1", "FORCE_COLOR", "1", "TERM", "xterm")));
    }

    @Test
    void anEmptyNoColorCountsAsNotSet() {
        assertTrue(onTerminal(Map.of("NO_COLOR", "", "TERM", "xterm")));
    }

    @Test
    void forceColorColoursWithoutATerminal() {
        assertTrue(withoutTerminal(Map.of("FORCE_COLOR", "1")));
        assertTrue(withoutTerminal(Map.of("FORCE_COLOR", "1", "TERM", "dumb")));
    }

    @Test
    void anEmptyForceColorOrTermCountsAsNotSet() {
        assertFalse(withoutTerminal(Map.of("FORCE_COLOR", "")));
        assertFalse(onTerminal(Map.of("TERM", "")));
    }

    @Test
    void aDumbTerminalHasNoColourEvenWithAnotherSign() {
        assertFalse(onTerminal(Map.of("TERM", "dumb", "WT_SESSION", "1")));
    }

    @Test
    void noTerminalMeansNoColour() {
        assertFalse(withoutTerminal(Map.of("TERM", "xterm", "WT_SESSION", "1")));
    }

    @Test
    void aTerminalWithoutAnySignHasNoColour() {
        assertFalse(onTerminal(Map.of()));
        assertFalse(onTerminal(Map.of("ConEmuANSI", "OFF", "TERM_PROGRAM", "other")));
    }

    @Test
    void eachSignOfACapableTerminalColours() {
        List<Map<String, String>> signs = List.of(
                Map.of("WT_SESSION", "1"),
                Map.of("ANSICON", "1"),
                Map.of("ConEmuANSI", "ON"),
                Map.of("TERM_PROGRAM", "vscode"),
                Map.of("TERM", "xterm"));

        for (Map<String, String> sign : signs) {
            assertTrue(onTerminal(sign), sign.toString());
        }
    }
}
