// --- about start ---
// desc: Tests ConsoleConfigFile: key, defaults, environment names, refused texts, contract kit.
// outline: ConsoleConfigFileTest
// --- about end ---
package org.aristonis.diwan.console.config;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.List;
import java.util.Map;
import java.util.stream.Stream;
import org.aristonis.diwan.console.CommandKernel;
import org.aristonis.diwan.console.internal.config.MapConfigSource;
import org.aristonis.diwan.contracts.config.ConfigValues;
import org.aristonis.diwan.contracts.config.exception.DiwanContractsConfigValueInvalidException;
import org.aristonis.diwan.contracts.console.ConsoleKernel;
import org.aristonis.diwan.contracts.error.DiwanContractsErrorCode;
import org.aristonis.diwan.contracts.testing.config.ConfigFileContract;
import org.junit.jupiter.api.DynamicTest;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestFactory;

class ConsoleConfigFileTest {

    private static Map<String, Object> values(Map<String, String> env) {
        return new ConsoleConfigFile()
                .values(new MapConfigSource(ConfigValues.copyTree(env), ""));
    }

    @TestFactory
    Stream<DynamicTest> passesTheConfigFileContract() {
        return new ConfigFileContract(ConsoleConfigFile::new).checks().stream()
                .map(check -> DynamicTest.dynamicTest(check.name(), check::run));
    }

    @Test
    void keyIsConsole() {
        assertEquals("console", new ConsoleConfigFile().key());
    }

    @Test
    void emptyEnvGivesTheThreeDefaultsInAFixedOrder() {
        Map<String, Object> values = values(Map.of());

        assertEquals(
                List.of(Map.entry("max_call_depth", (Object) 16),
                        Map.entry("stop_timeout", (Object) 30),
                        Map.entry("question_tries", (Object) 3)),
                List.copyOf(values.entrySet()));
    }

    @Test
    void theDefaultsEqualThoseOfTheKernel() {
        Map<String, Object> values = values(Map.of());

        assertEquals(ConsoleKernel.DEFAULT_MAX_CALL_DEPTH, values.get("max_call_depth"));
        assertEquals(
                (int) CommandKernel.DEFAULT_STOP_TIMEOUT.getSeconds(), values.get("stop_timeout"));
        assertEquals(CommandKernel.DEFAULT_QUESTION_TRIES, values.get("question_tries"));
    }

    @Test
    void eachSettingIsReadFromItsEnvironmentName() {
        Map<String, Object> values = values(Map.of(
                "CONSOLE_MAX_CALL_DEPTH", "4",
                "CONSOLE_STOP_TIMEOUT", "5",
                "CONSOLE_QUESTION_TRIES", "6"));

        assertEquals(
                Map.of("max_call_depth", 4, "stop_timeout", 5, "question_tries", 6), values);
    }

    @Test
    void aTextThatIsNoWholeNumberIsRefusedByItsNameWithoutTheText() {
        for (String name : List.of(
                "CONSOLE_MAX_CALL_DEPTH", "CONSOLE_STOP_TIMEOUT", "CONSOLE_QUESTION_TRIES")) {
            for (String text : List.of("", "abc", "99999999999")) {
                DiwanContractsConfigValueInvalidException error = assertThrows(
                        DiwanContractsConfigValueInvalidException.class,
                        () -> values(Map.of(name, text)));

                assertEquals(DiwanContractsErrorCode.CONFIG_VALUE_INVALID, error.errorCode());
                assertEquals(name, error.context().get("key"));
                if (!text.isEmpty()) {
                    assertFalse(error.getMessage().contains(text), name);
                }
            }
        }
    }
}
