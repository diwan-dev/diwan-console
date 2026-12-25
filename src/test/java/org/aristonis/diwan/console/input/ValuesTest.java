// --- about start ---
// desc: Tests the value types of Values for text, numbers and a client's own type: labels, what
//   each reads and refuses, and the empty word list.
// outline: ValuesTest, assertEmptyAndUnmodifiable
// --- about end ---
package org.aristonis.diwan.console.input;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.io.IOException;
import java.math.BigDecimal;
import java.util.List;
import org.aristonis.diwan.console.internal.ListChecks;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class ValuesTest {

    @Test
    void labelsNameWhatIsAccepted() {
        assertEquals("text", Values.text().label());
        assertEquals("integer", Values.integer().label());
        assertEquals("integer", Values.longNumber().label());
        assertEquals("decimal of at most 1000 characters", Values.decimal().label());
        assertEquals("decimal of at most 10 characters", Values.decimal(10).label());
        assertEquals(1000, Values.DEFAULT_MAX_DECIMAL_LENGTH);
    }

    @Test
    void textKeepsTheWordAsItIs() throws Exception {
        assertEquals("", Values.text().read(""));
        assertEquals(" \"x\" *.txt\n", Values.text().read(" \"x\" *.txt\n"));
    }

    @Test
    void numberTypesReadTheirValues() throws Exception {
        assertEquals(Integer.valueOf(5), Values.integer().read("05"));
        assertEquals(Long.valueOf(3000000000L), Values.longNumber().read("3000000000"));
        assertEquals(new BigDecimal("1.50"), Values.decimal().read("1.50"));
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "+5", "1e3", "\u0665", " 5", "5 ", "5\n"})
    void numberTypesRefuseOtherForms(String text) {
        assertThrows(NumberFormatException.class, () -> Values.integer().read(text));
        assertThrows(NumberFormatException.class, () -> Values.longNumber().read(text));
        assertThrows(NumberFormatException.class, () -> Values.decimal().read(text));
    }

    @Test
    void decimalRefusesMoreThanItsLimit() throws Exception {
        ValueType<BigDecimal> type = Values.decimal(10);

        assertEquals(new BigDecimal("1234567890"), type.read("1234567890"));
        assertThrows(NumberFormatException.class, () -> type.read("12345678901"));
    }

    @Test
    void decimalHasADefaultLimit() {
        String pastLimit = "1".repeat(1001);

        assertThrows(NumberFormatException.class, () -> Values.decimal().read(pastLimit));
    }

    @ParameterizedTest
    @ValueSource(ints = {0, -1, Integer.MIN_VALUE})
    void decimalLimitBelowOneIsRefused(int maxLength) {
        assertThrows(IllegalArgumentException.class, () -> Values.decimal(maxLength));
    }

    @Test
    void clientTypeReadsThroughItsReader() throws Exception {
        ValueType<CharSequence> type = Values.of("reversed", text -> new StringBuilder(text)
                .reverse());

        assertEquals("reversed", type.label());
        assertEquals("cba", type.read("abc").toString());
    }

    @Test
    void clientTypePassesNullOn() throws Exception {
        ValueType<String> type = Values.of("nothing", text -> null);

        assertNull(type.read("x"));
    }

    @Test
    void clientTypePassesTheFailureOfItsReaderOn() {
        IOException failure = new IOException("broken");
        ValueType<String> type = Values.of("file", text -> {
            throw failure;
        });

        IOException thrown = assertThrows(IOException.class, () -> type.read("x"));

        assertSame(failure, thrown);
    }

    @Test
    void clientTypeNeedsALabelAndAReader() {
        assertThrows(NullPointerException.class, () -> Values.of(null, text -> text));
        assertThrows(NullPointerException.class, () -> Values.of("name", null));
    }

    @ParameterizedTest
    @ValueSource(strings = {"", " ", "\t\n", "\u2003"})
    void clientTypeRefusesABlankLabel(String label) {
        assertThrows(IllegalArgumentException.class, () -> Values.of(label, text -> text));
    }

    @Test
    void typesOtherThanAChoiceListNoWordsAndTheListRefusesChanges() {
        assertEmptyAndUnmodifiable(Values.text().words());
        assertEmptyAndUnmodifiable(Values.integer().words());
        assertEmptyAndUnmodifiable(Values.longNumber().words());
        assertEmptyAndUnmodifiable(Values.decimal().words());
        assertEmptyAndUnmodifiable(Values.of("own", text -> text).words());
    }

    @Test
    void aValueTypeWithoutWordsOfItsOwnListsNone() {
        ValueType<String> type = new ValueType<String>() {
            @Override
            public String label() {
                return "own";
            }

            @Override
            public String read(String text) {
                return text;
            }
        };

        assertEmptyAndUnmodifiable(type.words());
    }

    private static void assertEmptyAndUnmodifiable(List<String> words) {
        assertEquals(List.of(), words);
        ListChecks.assertRefusesEveryChange(words, "x");
    }
}
