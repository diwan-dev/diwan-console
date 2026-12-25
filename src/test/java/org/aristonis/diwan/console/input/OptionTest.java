// --- about start ---
// desc: Tests Option: the readers of each factory, short names, copies and identity, bad and
//   reserved names and toString.
// outline: OptionTest
// --- about end ---
package org.aristonis.diwan.console.input;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.aristonis.diwan.console.exception.BadDefinitionReason;
import org.aristonis.diwan.console.exception.DiwanConsoleBadDefinitionException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.function.Executable;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class OptionTest {

    private final ValueType<String> text = Values.text();

    @Test
    void flagHasTheFlagTypeAndNoDefault() {
        Option<Boolean> option = Option.flag("force");

        assertEquals("force", option.name());
        assertEquals("", option.description());
        assertEquals("flag", option.type().label());
        assertTrue(option.isFlag());
        assertFalse(option.isRequired());
        assertFalse(option.isList());
        assertEquals(Optional.empty(), option.defaultValue());
        assertEquals(Optional.empty(), option.shortName());
    }

    @Test
    void valueOptionKeepsItsDefault() {
        ValueType<Integer> type = Values.integer();

        Option<Integer> option = Option.value("limit", type, 10);

        assertEquals("limit", option.name());
        assertSame(type, option.type());
        assertFalse(option.isFlag());
        assertFalse(option.isRequired());
        assertFalse(option.isList());
        assertEquals(Optional.of(10), option.defaultValue());
    }

    @Test
    void optionalOptionHasTheTypeOfOneElement() {
        Option<Optional<String>> option = Option.optional("color", text);

        assertEquals("color", option.name());
        assertSame(text, option.type());
        assertFalse(option.isFlag());
        assertFalse(option.isRequired());
        assertFalse(option.isList());
        assertEquals(Optional.empty(), option.defaultValue());
    }

    @Test
    void listOptionHasTheTypeOfOneElement() {
        Option<List<String>> option = Option.list("tag", text);

        assertEquals("tag", option.name());
        assertSame(text, option.type());
        assertFalse(option.isFlag());
        assertFalse(option.isRequired());
        assertTrue(option.isList());
        assertEquals(Optional.empty(), option.defaultValue());
    }

    @Test
    void shortNameAndDescriptionReturnCopiesThatKeepEachOther() {
        Option<Boolean> original = Option.flag("force");

        Option<Boolean> shortened = original.shortName('f');
        Option<Boolean> described = shortened.description("Do it anyway");

        assertNotSame(original, shortened);
        assertEquals(Optional.empty(), original.shortName());
        assertEquals("", shortened.description());
        assertEquals(Optional.of('f'), described.shortName());
        assertEquals("Do it anyway", described.description());
        assertTrue(described.isFlag());
        assertEquals(Optional.of('f'),
                original.description("d").shortName('f').shortName());
    }

    @Test
    void aSecondShortNameReplacesTheFirst() {
        Option<Boolean> option = Option.flag("force").shortName('f').shortName('F');

        assertEquals(Optional.of('F'), option.shortName());
    }

    @ParameterizedTest
    @ValueSource(chars = {'H', 'N', 'Q', '4', 'x', 'Z'})
    void acceptsAShortNameThatIsNotReserved(char name) {
        Option<Boolean> option = Option.flag("force").shortName(name);

        assertEquals(Optional.of(name), option.shortName());
    }

    @Test
    void everyCopyOfOneOptionIsTheSameMapKey() {
        Option<Boolean> original = Option.flag("force");
        Option<Boolean> described = original.description("d");
        Option<Boolean> shortened = described.shortName('x');
        Map<Input<?>, String> values = new HashMap<>();
        values.put(original, "kept");

        assertEquals(original, described);
        assertEquals(original, shortened);
        assertEquals(shortened, original);
        assertEquals(original.hashCode(), described.hashCode());
        assertEquals(original.hashCode(), shortened.hashCode());
        assertEquals("kept", values.get(shortened));
    }

    @Test
    void twoOptionsWithOneNameAreNotEqual() {
        Option<Boolean> first = Option.flag("force");
        Option<Boolean> second = Option.flag("force");

        assertNotEquals(first, second);
        assertNotEquals(first.shortName('f'), second.shortName('f'));
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "Limit", "4x", "--limit", "limit=", "limit\n", "limit\r"})
    void refusesABadName(String bad) {
        String name = new String(bad);

        assertDefinitionError(bad, BadDefinitionReason.BAD_NAME, () -> Option.flag(name));
        assertDefinitionError(bad, BadDefinitionReason.BAD_NAME,
                () -> Option.value(name, text, "x"));
        assertDefinitionError(bad, BadDefinitionReason.BAD_NAME,
                () -> Option.optional(name, text));
        assertDefinitionError(bad, BadDefinitionReason.BAD_NAME, () -> Option.list(name, text));
    }

    @ParameterizedTest
    @ValueSource(strings = {"help", "quiet", "verbose", "vv", "vvv", "no-interaction", "ansi",
            "no-ansi", "version", "silent", "env"})
    void refusesAReservedName(String reserved) {
        String name = new String(reserved);

        assertDefinitionError(reserved, BadDefinitionReason.RESERVED_NAME,
                () -> Option.flag(name));
        assertDefinitionError(reserved, BadDefinitionReason.RESERVED_NAME,
                () -> Option.value(name, text, null));
        assertDefinitionError(reserved, BadDefinitionReason.RESERVED_NAME,
                () -> Option.optional(name, text));
        assertDefinitionError(reserved, BadDefinitionReason.RESERVED_NAME,
                () -> Option.list(name, text));
    }

    @ParameterizedTest
    @ValueSource(chars = {'h', 'q', 'v', 'n', 'V'})
    void refusesAReservedShortName(char name) {
        Option<Boolean> option = Option.flag("force");

        assertDefinitionError("force", BadDefinitionReason.RESERVED_SHORT_NAME,
                () -> option.shortName(name));
    }

    @ParameterizedTest
    @ValueSource(chars = {'-', '=', ' ', '\n', '\r', '\u00e9', '\u0665'})
    void refusesABadShortName(char name) {
        Option<Boolean> option = Option.flag("force");

        assertDefinitionError("force", BadDefinitionReason.BAD_SHORT_NAME,
                () -> option.shortName(name));
    }

    @Test
    void refusesANullDefault() {
        assertDefinitionError("limit", BadDefinitionReason.NULL_DEFAULT,
                () -> Option.value("limit", Values.integer(), null));
    }

    @Test
    void reportsABadNameBeforeANullDefault() {
        assertDefinitionError("Limit", BadDefinitionReason.BAD_NAME,
                () -> Option.value("Limit", text, null));
    }

    @Test
    void refusesNullNameTypeAndDescription() {
        Option<Boolean> option = Option.flag("force");

        assertThrows(NullPointerException.class, () -> Option.flag(null));
        assertThrows(NullPointerException.class, () -> Option.value(null, text, "x"));
        assertThrows(NullPointerException.class, () -> Option.value("limit", null, null));
        assertThrows(NullPointerException.class, () -> Option.optional("limit", null));
        assertThrows(NullPointerException.class, () -> Option.list(null, text));
        assertThrows(NullPointerException.class, () -> option.description(null));
    }

    @Test
    void toStringHoldsOnlyTheKindAndTheName() {
        Option<String> option = Option.value("limit", text, "zqxsecret")
                .description("zqxsecret")
                .shortName('z');

        assertEquals("option limit", option.toString());
    }

    private static void assertDefinitionError(String name, BadDefinitionReason reason,
            Executable definition) {
        DiwanConsoleBadDefinitionException error =
                assertThrows(DiwanConsoleBadDefinitionException.class, definition);
        assertEquals(reason, error.reason());
        assertEquals(name, error.name());
    }
}
