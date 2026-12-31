// --- about start ---
// desc: Tests Conversion: the accepted value, each kind of refusal, what it keeps of a failure and
//   the words that tell what is expected.
// outline: ConversionTest
// --- about end ---
package org.aristonis.diwan.console.internal.token;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import org.aristonis.diwan.console.input.ValueType;
import org.aristonis.diwan.console.input.Values;
import org.junit.jupiter.api.Test;

class ConversionTest {

    private static final String SECRET = "zqxsecret";

    private enum Colour {
        RED, GREEN
    }

    @Test
    void anAcceptedWordGivesItsValue() {
        Conversion conversion = Conversion.of(Values.integer(), "0");

        assertTrue(conversion.isAccepted());
        assertEquals(0, conversion.value());
        assertEquals("", conversion.causeType());
    }

    @Test
    void aFailureRefusesAndKeepsOnlyItsClassName() {
        ValueType<String> type = Values.of("ticket", text -> {
            throw new IllegalStateException(text);
        });

        Conversion conversion = Conversion.of(type, SECRET);

        assertFalse(conversion.isAccepted());
        assertNull(conversion.value());
        assertEquals("java.lang.IllegalStateException", conversion.causeType());
    }

    @Test
    void aNullValueRefusesWithoutACause() {
        ValueType<String> type = Values.of("ticket", text -> null);

        Conversion conversion = Conversion.of(type, SECRET);

        assertFalse(conversion.isAccepted());
        assertNull(conversion.value());
        assertEquals("", conversion.causeType());
    }

    @Test
    void anInterruptRefusesAndStaysSet() {
        ValueType<String> type = Values.of("ticket", text -> {
            throw new InterruptedException(text);
        });

        try {
            Conversion conversion = Conversion.of(type, SECRET);

            assertFalse(conversion.isAccepted());
            assertEquals("java.lang.InterruptedException", conversion.causeType());
            assertTrue(Thread.interrupted());
        } finally {
            // Clears the flag when an assertion fails first, so no later test inherits it.
            Thread.interrupted();
        }
    }

    @Test
    void anErrorPassesThrough() {
        AssertionError thrown = new AssertionError("boom");
        ValueType<String> type = Values.of("ticket", text -> {
            throw thrown;
        });

        assertSame(thrown,
                assertThrows(AssertionError.class, () -> Conversion.of(type, SECRET)));
    }

    @Test
    void theTextFormHoldsNeitherTheWordNorTheValue() {
        ValueType<String> type = Values.of("ticket", text -> "value-of-" + text);

        String form = Conversion.of(type, SECRET).toString();

        assertFalse(form.contains(SECRET), form);
    }

    @Test
    void refusesANullTypeAndANullWord() {
        ValueType<String> text = Values.text();

        assertThrows(NullPointerException.class, () -> Conversion.of(null, "a"));
        assertThrows(NullPointerException.class, () -> Conversion.of(text, null));
    }

    @Test
    void aFixedSetIsExpectedByItsWords() {
        assertEquals("one of red, green",
                Conversion.expectedOf(Values.choice(Colour.values())));
    }

    @Test
    void anOpenSetIsExpectedByItsLabel() {
        assertEquals("ticket", Conversion.expectedOf(Values.of("ticket", text -> text)));
    }

    @Test
    void aTypeThatFailsToDescribeItselfExpectsNothing() {
        ValueType<String> type = new ValueType<String>() {
            @Override
            public String label() {
                throw new IllegalStateException(SECRET);
            }

            @Override
            public String read(String text) {
                return text;
            }

            @Override
            public List<String> words() {
                return List.of();
            }
        };

        assertEquals("", Conversion.expectedOf(type));
    }
}
