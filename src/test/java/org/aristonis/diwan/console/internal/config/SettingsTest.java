// --- about start ---
// desc: Tests Settings: defaults, both routes, when the values are read, ranges and refused forms.
// outline: SettingsTest
// --- about end ---
package org.aristonis.diwan.console.internal.config;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.io.PrintWriter;
import java.io.StringWriter;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;
import org.aristonis.diwan.console.CommandKernel;
import org.aristonis.diwan.console.DiwanConsoleErrorCode;
import org.aristonis.diwan.console.config.ConsoleConfigFile;
import org.aristonis.diwan.console.exception.DiwanConsoleConfigException;
import org.aristonis.diwan.contracts.config.ConfigFile;
import org.aristonis.diwan.contracts.config.ConfigSource;
import org.aristonis.diwan.contracts.config.ConfigValues;
import org.aristonis.diwan.contracts.config.exception.DiwanContractsConfigValueInvalidException;
import org.aristonis.diwan.contracts.console.ConsoleKernel;
import org.aristonis.diwan.contracts.error.DiwanContractsErrorCode;
import org.aristonis.diwan.contracts.error.DiwanException;
import org.junit.jupiter.api.Test;

class SettingsTest {

    private static final String MARKER = "typed-marker";

    private static ConfigSource source(Map<String, ?> tree) {
        return new MapConfigSource(ConfigValues.copyTree(tree), "");
    }

    private static ConfigSource config(String name, Object value) {
        return source(Map.of("console", Map.of(name, value)));
    }

    private static ConfigFile file(String key, Map<String, Object> values) {
        return new ConfigFile() {
            @Override
            public String key() {
                return key;
            }

            @Override
            public Map<String, Object> values(ConfigSource env) {
                return values;
            }
        };
    }

    private static Settings loaded(Settings settings) {
        settings.load();
        return settings;
    }

    private static void assertValues(Settings settings, int depth, int timeout, int tries) {
        assertEquals(
                List.of(depth, timeout, tries),
                List.of(
                        settings.maxCallDepth(),
                        (int) settings.stopTimeout().getSeconds(),
                        settings.questionTries()));
    }

    private static void assertOutOfRange(Settings settings, String key) {
        DiwanConsoleConfigException error =
                assertThrows(DiwanConsoleConfigException.class, settings::load);

        assertEquals(DiwanConsoleErrorCode.INVALID_CONFIG, error.errorCode());
        assertEquals(key, error.key());
        assertValues(settings, 16, 30, 3);
    }

    private static void assertWrongForm(Settings settings, String key) {
        DiwanContractsConfigValueInvalidException error =
                assertThrows(DiwanContractsConfigValueInvalidException.class, settings::load);

        assertEquals(DiwanContractsErrorCode.CONFIG_VALUE_INVALID, error.errorCode());
        assertEquals(key, error.context().get("key"));
        StringWriter trace = new StringWriter();
        error.printStackTrace(new PrintWriter(trace, true));
        assertFalse(trace.toString().contains(MARKER));
        assertFalse(String.valueOf(error.context()).contains(MARKER));
        assertValues(settings, 16, 30, 3);
    }

    @Test
    void noSettingsGiveTheDefaultsOnEveryRoute() {
        for (Settings settings : List.of(
                Settings.defaults(),
                Settings.of(source(Map.of())),
                Settings.of(new ConsoleConfigFile(), source(Map.of())))) {
            assertValues(loaded(settings), 16, 30, 3);
        }
    }

    @Test
    void theDefaultsEqualThoseOfTheKernel() {
        assertValues(
                Settings.defaults(),
                ConsoleKernel.DEFAULT_MAX_CALL_DEPTH,
                (int) CommandKernel.DEFAULT_STOP_TIMEOUT.getSeconds(),
                CommandKernel.DEFAULT_QUESTION_TRIES);
    }

    @Test
    void theEnvironmentAndTheConfigurationGiveTheSameValues() {
        ConfigSource env = source(Map.of(
                "CONSOLE_MAX_CALL_DEPTH", "4",
                "CONSOLE_STOP_TIMEOUT", "5",
                "CONSOLE_QUESTION_TRIES", "6"));
        ConfigSource config = source(Map.of("console",
                Map.of("max_call_depth", 4, "stop_timeout", 5, "question_tries", 6)));

        assertValues(loaded(Settings.of(new ConsoleConfigFile(), env)), 4, 5, 6);
        assertValues(loaded(Settings.of(config)), 4, 5, 6);
    }

    @Test
    void theLowestAllowedValuesAreKept() {
        ConfigSource config = source(Map.of("console",
                Map.of("max_call_depth", 1, "stop_timeout", 0, "question_tries", 1)));

        assertValues(loaded(Settings.of(config)), 1, 0, 1);
    }

    @Test
    void creatingSettingsReadsNothing() {
        AtomicInteger reads = new AtomicInteger();
        ConfigFile failing = new ConfigFile() {
            @Override
            public String key() {
                reads.incrementAndGet();
                return "console";
            }

            @Override
            public Map<String, Object> values(ConfigSource env) {
                reads.incrementAndGet();
                throw new IllegalStateException("read");
            }
        };

        Settings settings = Settings.of(failing, source(Map.of()));

        assertEquals(0, reads.get());
        assertValues(settings, 16, 30, 3);
        assertThrows(IllegalStateException.class, settings::load);
        assertValues(settings, 16, 30, 3);
    }

    @Test
    void theDefaultsHoldUntilTheValuesAreLoaded() {
        Settings settings = Settings.of(config("stop_timeout", 5));

        assertValues(settings, 16, 30, 3);
        assertValues(loaded(settings), 16, 5, 3);
    }

    @Test
    void aValueBelowItsRangeIsNamedByItsFullKey() {
        assertOutOfRange(Settings.of(config("max_call_depth", 0)), "console.max_call_depth");
        assertOutOfRange(Settings.of(config("stop_timeout", -1)), "console.stop_timeout");
        assertOutOfRange(Settings.of(config("question_tries", 0)), "console.question_tries");
        assertOutOfRange(
                Settings.of(
                        new ConsoleConfigFile(),
                        source(Map.of("CONSOLE_STOP_TIMEOUT", "-1"))),
                "console.stop_timeout");
    }

    @Test
    void oneBadValueKeepsAllThreeDefaults() {
        ConfigSource config = source(Map.of("console",
                Map.of("max_call_depth", 4, "stop_timeout", 5, "question_tries", 0)));

        assertOutOfRange(Settings.of(config), "console.question_tries");
    }

    @Test
    void aNumberThatIsTooLargeIsRefusedWithoutItsText() {
        Settings settings = Settings.of(config("stop_timeout", "99999999999"));

        DiwanException refused = assertThrows(DiwanException.class, settings::load);

        StringWriter trace = new StringWriter();
        refused.printStackTrace(new PrintWriter(trace, true));
        assertFalse(trace.toString().contains("99999999999"), trace.toString());
        assertFalse(refused.context().toString().contains("99999999999"));
    }

    @Test
    void aValueInAWrongFormIsRefusedWithoutItsText() {
        for (String text : List.of("", MARKER, "99999999999")) {
            assertWrongForm(
                    Settings.of(config("stop_timeout", text)), "console.stop_timeout");
        }
        assertWrongForm(
                Settings.of(
                        new ConsoleConfigFile(),
                        source(Map.of("CONSOLE_STOP_TIMEOUT", MARKER))),
                "CONSOLE_STOP_TIMEOUT");
    }

    @Test
    void aGroupOrAListUnderAKeyIsRefused() {
        for (String name : List.of("max_call_depth", "stop_timeout", "question_tries")) {
            for (Object value : List.of(Map.of("a", 1), List.of(1))) {
                Map<String, Object> values = new LinkedHashMap<>();
                values.put(name, value);

                assertWrongForm(Settings.of(config(name, value)), "console." + name);
                assertWrongForm(
                        Settings.of(file("console", values), source(Map.of())),
                        "console." + name);
            }
        }
    }

    @Test
    void aConfigFileWithAnotherTopKeyIsRefused() {
        Settings settings =
                Settings.of(file("shell", Map.of("stop_timeout", 5)), source(Map.of()));

        assertOutOfRange(settings, "console");
    }

    @Test
    void aNullArgumentIsRefused() {
        assertThrows(NullPointerException.class, () -> Settings.of(null));
        assertThrows(NullPointerException.class, () -> Settings.of(null, source(Map.of())));
        assertThrows(
                NullPointerException.class, () -> Settings.of(new ConsoleConfigFile(), null));
    }
}
