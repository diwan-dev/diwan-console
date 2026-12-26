// --- about start ---
// desc: Tests the flags RunFlags reads from the words of a run: help, version, the verbosity level
//   and no interaction, and which words are not flags.
// outline: RunFlagsTest, of
// --- about end ---
package org.aristonis.diwan.console.internal.token;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import org.aristonis.diwan.console.Verbosity;
import org.aristonis.diwan.console.internal.ListChecks;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.ValueSource;

class RunFlagsTest {

    @ParameterizedTest
    @CsvSource({
        "-q, QUIET",
        "--quiet, QUIET",
        "-v, VERBOSE",
        "--verbose, VERBOSE",
        "-vv, VERY_VERBOSE",
        "-vvv, DEBUG"
    })
    void eachLevelWordAloneGivesItsLevel(String word, Verbosity level) {
        assertEquals(level, of(word).level(Verbosity.NORMAL));
        assertTrue(RunFlags.isRunWord(new String(word.toCharArray())));
    }

    @ParameterizedTest
    @ValueSource(strings = {"--help", "-h"})
    void eachHelpWordAsksForHelp(String word) {
        RunFlags flags = of(word);

        assertTrue(flags.isHelp());
        assertFalse(flags.isVersion());
        assertEquals(Verbosity.NORMAL, flags.level(Verbosity.NORMAL));
        assertFalse(RunFlags.isRunWord(word));
    }

    @ParameterizedTest
    @ValueSource(strings = {"--version", "-V"})
    void eachVersionWordAsksForTheVersionAndIsNoLevel(String word) {
        RunFlags flags = of(word);

        assertTrue(flags.isVersion());
        assertFalse(flags.isHelp());
        assertEquals(Verbosity.NORMAL, flags.level(Verbosity.NORMAL));
        assertFalse(RunFlags.isRunWord(word));
    }

    @ParameterizedTest
    @ValueSource(strings = {"-n", "--no-interaction"})
    void eachNoInteractionWordForbidsAskingAndIsNoOtherFlag(String word) {
        RunFlags flags = of("a", word);

        assertTrue(flags.isNoInteraction());
        assertFalse(flags.isHelp());
        assertFalse(flags.isVersion());
        assertEquals(Verbosity.NORMAL, flags.level(Verbosity.NORMAL));
        assertTrue(RunFlags.isRunWord(new String(word.toCharArray())));
    }

    @Test
    void withoutAnOwnWordAskingIsNotForbidden() {
        assertFalse(of("users:prune", "-q").isNoInteraction());
        assertFalse(of().isNoInteraction());
    }

    @Test
    void theSmallVIsALevelAndNotTheVersion() {
        assertFalse(of("-v").isVersion());
    }

    @Test
    void helpWinsOverVersionInBothOrders() {
        assertTrue(of("--help", "--version").isHelp());
        assertFalse(of("--help", "--version").isVersion());
        assertTrue(of("-V", "-h").isHelp());
        assertFalse(of("-V", "-h").isVersion());
    }

    @Test
    void quietWinsOverEveryVerboseWordInAnyOrder() {
        assertEquals(Verbosity.QUIET, of("-q", "-vvv").level(Verbosity.NORMAL));
        assertEquals(Verbosity.QUIET, of("-vvv", "-q").level(Verbosity.NORMAL));
        assertEquals(Verbosity.QUIET, of("-v", "--quiet", "-vv").level(Verbosity.DEBUG));
    }

    @Test
    void theHighestVerboseWordWinsInAnyOrder() {
        assertEquals(Verbosity.DEBUG, of("-v", "-vvv", "-vv").level(Verbosity.NORMAL));
        assertEquals(Verbosity.DEBUG, of("-vvv", "--verbose").level(Verbosity.NORMAL));
        assertEquals(Verbosity.VERY_VERBOSE, of("-vv", "-v").level(Verbosity.NORMAL));
    }

    @ParameterizedTest
    @EnumSource(Verbosity.class)
    void withoutAnOwnWordTheLevelIsTheOuterOne(Verbosity outer) {
        assertEquals(outer, of("users:prune", "--days=3").level(outer));
        assertEquals(outer, of().level(outer));
    }

    @Test
    void anOwnWordReplacesAHigherOuterLevel() {
        assertEquals(Verbosity.VERBOSE, of("-v").level(Verbosity.DEBUG));
    }

    @Test
    void aQuietOuterLevelStaysQuiet() {
        assertEquals(Verbosity.QUIET, of("-v").level(Verbosity.QUIET));
        assertEquals(Verbosity.QUIET, of("-vvv").level(Verbosity.QUIET));
    }

    @Test
    void wordsAfterTwoDashesAreNoFlags() {
        RunFlags flags = of(
                "a", "--", "--help", "--version", "-q", "-vvv", "-h", "-V", "-n",
                "--no-interaction");

        assertFalse(flags.isHelp());
        assertFalse(flags.isVersion());
        assertFalse(flags.isNoInteraction());
        assertEquals(Verbosity.NORMAL, flags.level(Verbosity.NORMAL));
    }

    @Test
    void wordsBeforeTwoDashesStillCount() {
        RunFlags flags = of("-vv", "-h", "--", "-q");

        assertTrue(flags.isHelp());
        assertEquals(Verbosity.VERY_VERBOSE, flags.level(Verbosity.NORMAL));
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "-q\n", "-n ", " -v", "--help ", "--HELP", "-Q", "-H", "--Quiet", "-vvvv", "-qv", "--vv",
        "--verbose=2", "--quiet=1", "--silent", "-N", "--no-interaction=1", "--no-interactions",
        "--q", "-", "", "help", "version"
    })
    void aWordThatOnlyLooksLikeAFlagIsNone(String word) {
        RunFlags flags = of(word);

        assertFalse(flags.isHelp());
        assertFalse(flags.isVersion());
        assertEquals(Verbosity.NORMAL, flags.level(Verbosity.NORMAL));
        assertFalse(flags.isNoInteraction());
        assertFalse(RunFlags.isRunWord(word));
    }

    @Test
    void twoDashesAreNoRunWord() {
        assertFalse(RunFlags.isRunWord(new String("--".toCharArray())));
    }

    @Test
    void theAnswersDoNotChangeWhenTheGivenListDoes() {
        List<String> tokens = new ArrayList<>(Arrays.asList("-v"));
        RunFlags flags = RunFlags.of(tokens);

        tokens.set(0, "-q");
        tokens.add("--help");

        assertEquals(Verbosity.VERBOSE, flags.level(Verbosity.NORMAL));
        assertFalse(flags.isHelp());
    }

    @Test
    void theHelpAndVersionWordsAreReadOnlyLists() {
        assertEquals(Arrays.asList("--help", "-h"), RunFlags.HELP_WORDS);
        assertEquals(Arrays.asList("--version", "-V"), RunFlags.VERSION_WORDS);
        ListChecks.assertRefusesEveryChange(RunFlags.HELP_WORDS, "-x");
        ListChecks.assertRefusesEveryChange(RunFlags.VERSION_WORDS, "-x");
    }

    @Test
    void nullIsRefused() {
        List<String> withNull = Arrays.asList("a", null);
        RunFlags flags = of();

        assertThrows(NullPointerException.class, () -> RunFlags.of(null));
        assertThrows(NullPointerException.class, () -> RunFlags.of(withNull));
        assertThrows(NullPointerException.class, () -> flags.level(null));
    }

    /** Reads fresh copies of the words, so no flag can be found by identity. */
    private static RunFlags of(String... words) {
        List<String> tokens = new ArrayList<>();
        for (String word : words) {
            tokens.add(new String(word.toCharArray()));
        }
        return RunFlags.of(tokens);
    }
}
