// --- about start ---
// desc: Tests the values TokenReader gives for accepted words: arguments, long and short
//   options, the end of options, skipped level words, defaults, empties and lists.
// outline: TokenReaderTest, read, listOf
// --- about end ---
package org.aristonis.diwan.console.internal.token;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import org.aristonis.diwan.console.CommandSpec;
import org.aristonis.diwan.console.input.Argument;
import org.aristonis.diwan.console.input.Input;
import org.aristonis.diwan.console.input.Option;
import org.aristonis.diwan.console.input.Values;
import org.aristonis.diwan.console.internal.ListChecks;
import org.junit.jupiter.api.Test;

class TokenReaderTest {

    private static final Argument<String> SOURCE = Argument.required("source", Values.text());
    private static final Argument<List<String>> REST = Argument.list("rest", Values.text());
    private static final Option<Boolean> DRY_RUN = Option.flag("dry-run").shortName('d');
    private static final Option<Boolean> FIVE = Option.flag("five").shortName('5');
    private static final Option<Integer> LIMIT =
            Option.value("limit", Values.integer(), 30).shortName('l');
    private static final Option<Optional<String>> NAME = Option.optional("name", Values.text());
    private static final Option<List<String>> TAG =
            Option.list("tag", Values.text()).shortName('t');

    private static final CommandSpec SPEC =
            CommandSpec.of("copy").input(SOURCE, REST, DRY_RUN, FIVE, LIMIT, NAME, TAG);

    @Test
    void inputsNotTypedGetTheDefaultAnEmptyOptionalFalseOrAnEmptyList() {
        InputValues values = read("a");

        assertEquals("a", values.valueOf(SOURCE));
        assertEquals(List.of(), values.valueOf(REST));
        assertEquals(Boolean.FALSE, values.valueOf(DRY_RUN));
        assertEquals(Boolean.FALSE, values.valueOf(FIVE));
        assertEquals(30, values.valueOf(LIMIT));
        assertEquals(Optional.empty(), values.valueOf(NAME));
        assertEquals(List.of(), values.valueOf(TAG));
    }

    @Test
    void argumentsFillInOrderAndTheListTakesAllThatFollow() {
        InputValues values = read("a", "b", "-", "", "*.txt", "\"x\"", " y ");

        assertEquals("a", values.valueOf(SOURCE));
        assertEquals(List.of("b", "-", "", "*.txt", "\"x\"", " y "), values.valueOf(REST));
    }

    @Test
    void anEmptyWordIsTheValueOfARequiredArgument() {
        assertEquals("", read("").valueOf(SOURCE));
    }

    @Test
    void everyWordAfterTwoDashesIsAnArgument() {
        InputValues values = read("--", "-5", "--", "--dry-run", "-d");

        assertEquals("-5", values.valueOf(SOURCE));
        assertEquals(List.of("--", "--dry-run", "-d"), values.valueOf(REST));
        assertEquals(Boolean.FALSE, values.valueOf(DRY_RUN));
    }

    @Test
    void optionsMayStandBeforeAndAfterArguments() {
        InputValues values = read("--limit", "7", "a", "-d", "b", "--name", "n");

        assertEquals("a", values.valueOf(SOURCE));
        assertEquals(List.of("b"), values.valueOf(REST));
        assertEquals(7, values.valueOf(LIMIT));
        assertEquals(Boolean.TRUE, values.valueOf(DRY_RUN));
        assertEquals(Optional.of("n"), values.valueOf(NAME));
    }

    @Test
    void aShortNameThatIsADigitIsAKnownOption() {
        InputValues values = read("-5", "a");

        assertEquals(Boolean.TRUE, values.valueOf(FIVE));
        assertEquals("a", values.valueOf(SOURCE));
    }

    @Test
    void theEqualsFormTakesAValueThatStartsWithADash() {
        assertEquals(-5, read("a", "--limit=-5").valueOf(LIMIT));
    }

    @Test
    void theShortFormTakesTheNextWord() {
        assertEquals(8, read("a", "-l", "8").valueOf(LIMIT));
    }

    @Test
    void aLongOptionSplitsAtTheFirstEqualsSign() {
        assertEquals(Optional.of("a=b"), read("s", "--name=a=b").valueOf(NAME));
    }

    @Test
    void anEmptyEqualsPartIsTheEmptyValue() {
        assertEquals(Optional.of(""), read("s", "--name=").valueOf(NAME));
    }

    @Test
    void anEmptyNextWordIsTheValue() {
        InputValues values = read("--name", "", "s");

        assertEquals(Optional.of(""), values.valueOf(NAME));
        assertEquals("s", values.valueOf(SOURCE));
    }

    @Test
    void aTypedZeroReplacesTheDefault() {
        assertEquals(0, read("s", "--limit=0").valueOf(LIMIT));
    }

    @Test
    void aListOptionKeepsTheTypedOrderAcrossBothForms() {
        InputValues values = read("--tag=b", "s", "-t", "a", "--tag", "b");

        assertEquals(List.of("b", "a", "b"), values.valueOf(TAG));
    }

    @Test
    void aDefaultIsTheSameInstanceInEveryReading() {
        List<String> fallback = new ArrayList<>(List.of("x"));
        Option<List<String>> words =
                Option.value("words", Values.of("words", text -> List.of(text)), fallback);
        CommandSpec spec = CommandSpec.of("say").input(words);

        assertSame(fallback, TokenReader.read(spec, List.of()).valueOf(words));
        assertSame(fallback, TokenReader.read(spec, List.of()).valueOf(words));
    }

    @Test
    void anOptionalArgumentIsPresentOnlyWhenTyped() {
        Argument<Optional<String>> target = Argument.optional("target", Values.text());
        CommandSpec spec = CommandSpec.of("show").input(target);

        InputValues typed = TokenReader.read(spec, List.of("x"));
        InputValues empty = TokenReader.read(spec, List.of());

        assertEquals(Optional.of("x"), typed.valueOf(target));
        assertEquals(Optional.empty(), empty.valueOf(target));
    }

    @Test
    void aDefaultOfZeroIsReplacedOnlyByATypedValue() {
        Option<Integer> retries = Option.value("retries", Values.integer(), 0);
        CommandSpec spec = CommandSpec.of("send").input(retries);

        InputValues empty = TokenReader.read(spec, List.of());
        InputValues typed = TokenReader.read(spec, List.of("--retries=7"));

        assertEquals(0, empty.valueOf(retries));
        assertEquals(7, typed.valueOf(retries));
    }

    @Test
    void levelWordsAreSkippedWhereverTheyStandBeforeTwoDashes() {
        InputValues values =
                read("-q", "a", "--quiet", "-v", "b", "--verbose", "-vv", "-d", "-vvv");

        assertEquals("a", values.valueOf(SOURCE));
        assertEquals(List.of("b"), values.valueOf(REST));
        assertEquals(Boolean.TRUE, values.valueOf(DRY_RUN));
    }

    @Test
    void aLevelWordAfterTwoDashesIsAnArgument() {
        InputValues values = read("--", "-q", "-vv", "--verbose");

        assertEquals("-q", values.valueOf(SOURCE));
        assertEquals(List.of("-vv", "--verbose"), values.valueOf(REST));
    }

    @Test
    void aWordThatOnlyEndsLikeALevelWordIsAnArgument() {
        assertEquals(" -v", read(" -v").valueOf(SOURCE));
    }

    @Test
    void everyInputOfTheCommandIsHeld() {
        InputValues values = read("a");

        for (Input<?> input : List.of(SOURCE, REST, DRY_RUN, FIVE, LIMIT, NAME, TAG)) {
            assertTrue(values.holds(input), input.name());
        }
    }

    @Test
    void listValuesRefuseEveryChange() {
        InputValues values = read("s", "b", "a", "--tag=y", "--tag=x");
        assertEquals(List.of("b", "a"), values.valueOf(REST));
        assertEquals(List.of("y", "x"), values.valueOf(TAG));

        ListChecks.assertRefusesEveryChange(listOf(values, REST), "z");
        ListChecks.assertRefusesEveryChange(listOf(values, TAG), "z");
    }

    @Test
    void emptyListValuesRefuseEveryChange() {
        List<String> list = listOf(read("s"), TAG);
        assertEquals(List.of(), list);

        ListChecks.assertRefusesEveryChange(list, "z");
    }

    @Test
    void anAnswerIsTheValueOfAMissingArgument() {
        Argument<Integer> id =
                Argument.required("id", Values.integer()).askWhenMissing("Which user id?");
        CommandSpec spec = CommandSpec.of("show").input(id);

        InputValues values = TokenReader.read(spec, List.of(), argument -> 0);

        assertEquals(0, values.valueOf(id));
    }

    @Test
    void missingArgumentsAreAskedInTheDeclaredOrder() {
        Argument<String> first =
                Argument.required("zeta", Values.text()).askWhenMissing("Zeta?");
        Argument<String> second =
                Argument.required("alpha", Values.text()).askWhenMissing("Alpha?");
        CommandSpec spec = CommandSpec.of("show").input(first, second);
        List<Argument<?>> asked = new ArrayList<>();

        InputValues values = TokenReader.read(spec, List.of(), argument -> {
            asked.add(argument);
            return argument.name();
        });

        assertEquals(List.of(first, second), asked);
        assertEquals("zeta", values.valueOf(first));
        assertEquals("alpha", values.valueOf(second));
    }

    @Test
    void aTypedArgumentIsNotAskedForAlthoughItHasAQuestion() {
        Argument<String> first = Argument.required("from", Values.text()).askWhenMissing("From?");
        Argument<String> second = Argument.required("to", Values.text()).askWhenMissing("To?");
        CommandSpec spec = CommandSpec.of("move").input(first, second);
        List<Argument<?>> asked = new ArrayList<>();

        InputValues values = TokenReader.read(spec, List.of("a"), argument -> {
            asked.add(argument);
            return "b";
        });

        assertEquals(List.of(second), asked);
        assertEquals("a", values.valueOf(first));
        assertEquals("b", values.valueOf(second));
    }

    @Test
    void theNoInteractionWordsAreSkipped() {
        InputValues values = read("-n", "a", "--no-interaction", "b");

        assertEquals("a", values.valueOf(SOURCE));
        assertEquals(List.of("b"), values.valueOf(REST));
    }

    @Test
    void afterTwoDashesTheNoInteractionWordsAreArguments() {
        InputValues values = read("--", "-n", "--no-interaction");

        assertEquals("-n", values.valueOf(SOURCE));
        assertEquals(List.of("--no-interaction"), values.valueOf(REST));
    }

    @SuppressWarnings("unchecked")
    private static List<String> listOf(InputValues values, Input<List<String>> input) {
        return (List<String>) values.valueOf(input);
    }

    /** Reads fresh copies of the words, so no name can be found by identity. */
    private static InputValues read(String... words) {
        List<String> tokens = new ArrayList<>();
        for (String word : words) {
            tokens.add(new String(word.toCharArray()));
        }
        return TokenReader.read(SPEC, tokens);
    }
}
