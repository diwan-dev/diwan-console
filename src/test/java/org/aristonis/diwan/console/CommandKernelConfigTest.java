// --- about start ---
// desc: Tests the three settings through a built kernel: both ways to configure it, when they are
//   read, and what a bad value does.
// outline: CommandKernelConfigTest, application, environment, source, assertSettings,
//   assertRefused, fileOf
// --- about end ---
package org.aristonis.diwan.console;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.io.PrintWriter;
import java.io.StringWriter;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;
import org.aristonis.diwan.console.config.ConsoleConfigFile;
import org.aristonis.diwan.console.internal.config.MapConfigSource;
import org.aristonis.diwan.console.terminal.ScriptedTerminal;
import org.aristonis.diwan.console.terminal.Terminal;
import org.aristonis.diwan.contracts.config.ConfigFile;
import org.aristonis.diwan.contracts.config.ConfigSource;
import org.aristonis.diwan.contracts.config.ConfigValues;
import org.aristonis.diwan.contracts.error.DiwanException;
import org.junit.jupiter.api.Test;

class CommandKernelConfigTest {

    private static final String EOL = System.lineSeparator();

    @Test
    void aKernelWithoutSettingsHasTheDefaults() {
        CommandKernel kernel = CommandKernel.builder("shop", "1").build();

        assertSettings(kernel, 16, 30, 3);
        kernel.bootstrap();
        assertSettings(kernel, 16, 30, 3);
    }

    @Test
    void bothWaysToConfigureGiveTheSameValuesFromTheBootstrapOn() {
        CommandKernel fromConfig = CommandKernel.builder("shop", "1")
                .config(application(4, 5, 6))
                .build();
        CommandKernel fromFile = CommandKernel.builder("shop", "1")
                .config(new ConsoleConfigFile(), environment(4, 5, 6))
                .build();

        for (CommandKernel kernel : List.of(fromConfig, fromFile)) {
            assertSettings(kernel, 16, 30, 3);
            kernel.bootstrap();
            assertSettings(kernel, 4, 5, 6);
        }
    }

    @Test
    void theLastConfigCallWins() {
        CommandKernel fileLast = CommandKernel.builder("shop", "1")
                .config(application(4, 5, 6))
                .config(new ConsoleConfigFile(), environment(7, 8, 9))
                .build();
        CommandKernel sourceLast = CommandKernel.builder("shop", "1")
                .config(new ConsoleConfigFile(), environment(7, 8, 9))
                .config(application(4, 5, 6))
                .build();

        fileLast.bootstrap();
        sourceLast.bootstrap();

        assertSettings(fileLast, 7, 8, 9);
        assertSettings(sourceLast, 4, 5, 6);
    }

    @Test
    void theConfiguredDepthRefusesTheNextLevel() {
        AtomicInteger entries = new AtomicInteger();
        Command loop = Command.of(CommandSpec.of("loop"), run -> {
            entries.incrementAndGet();
            return run.call("loop");
        });
        CommandKernel kernel = CommandKernel.builder("shop", "1")
                .add(loop)
                .config(application(2, 30, 3))
                .build();
        StringWriter errors = new StringWriter();

        int status = kernel.handle(List.of("loop"), sink(), new PrintWriter(errors));

        assertEquals(1, status);
        assertEquals(2, entries.get());
        assertEquals("diwan.console.CALL_TOO_DEEP: the call of command loop is deeper than the"
                + " limit of 2 levels" + EOL, errors.toString());
    }

    @Test
    void theConfiguredTriesBoundAQuestion() {
        List<Object> received = new ArrayList<>();
        Command command = Command.of(CommandSpec.of("ask"), run -> {
            received.add(run.ask().confirm("Go?", false));
            return 0;
        });
        CommandKernel kernel = CommandKernel.builder("shop", "1")
                .add(command)
                .config(application(16, 30, 2))
                .build();
        ScriptedTerminal terminal = Terminal.scripted("maybe", "maybe", "yes");

        assertEquals(1, kernel.handle(List.of("ask"), terminal));

        assertEquals(List.of("Go? (yes/no) [no]: ", "Not a valid answer.\nGo? (yes/no) [no]: "),
                terminal.questions());
        assertEquals("diwan.console.NO_ANSWER: command ask got no valid answer in the allowed"
                + " tries" + EOL, terminal.errorText());
        assertEquals(List.of(), received);
    }

    @Test
    void aSettingOutOfRangeFailsTheRunWithItsKeyOnly() {
        assertRefused(source(Map.of("console", Map.of("stop_timeout", -1))),
                "diwan.console.INVALID_CONFIG: config [console.stop_timeout] is out of range,"
                        + " or the config file has another top key");
        assertRefused(source(Map.of("console", Map.of("question_tries", 0))),
                "diwan.console.INVALID_CONFIG: config [console.question_tries] is out of range,"
                        + " or the config file has another top key");
    }

    @Test
    void aSettingThatIsNoNumberFailsTheRunWithoutShowingIt() {
        assertRefused(source(Map.of("console", Map.of("max_call_depth", "abc"))),
                "diwan.contracts.CONFIG_VALUE_INVALID: Configuration value of key"
                        + " console.max_call_depth cannot be converted to int");
    }

    @Test
    void neitherConfigNorBuildReadsAnything() {
        AtomicInteger reads = new AtomicInteger();
        ConfigFile broken = new ConfigFile() {
            @Override
            public String key() {
                reads.incrementAndGet();
                return "other";
            }

            @Override
            public Map<String, Object> values(ConfigSource env) {
                reads.incrementAndGet();
                return Map.of();
            }
        };

        CommandKernel kernel = CommandKernel.builder("shop", "1")
                .config(broken, source(Map.of()))
                .build();

        assertEquals(0, reads.get());
        DiwanException thrown = assertThrows(DiwanException.class, kernel::bootstrap);
        assertEquals("diwan.console.INVALID_CONFIG: config [console] is out of range, or the"
                + " config file has another top key", thrown.getMessage());
    }

    @Test
    void twoKernelsOfOneBuilderReadTheirOwnSettings() {
        AtomicInteger depth = new AtomicInteger(4);
        CommandKernel.Builder builder = CommandKernel.builder("shop", "1")
                .config(fileOf(depth), source(Map.of()));
        CommandKernel first = builder.build();
        CommandKernel second = builder.build();
        CommandKernel unused = builder.build();

        first.bootstrap();
        depth.set(5);
        second.bootstrap();

        assertEquals(4, first.maxCallDepth());
        assertEquals(5, second.maxCallDepth());
        assertEquals(16, unused.maxCallDepth());
    }

    private static void assertRefused(ConfigSource config, String line) {
        List<String> steps = new ArrayList<>();
        CommandKernel kernel = CommandKernel.builder("shop", "1")
                .add(Command.of(CommandSpec.of("x"), run -> {
                    steps.add("command");
                    return 0;
                }))
                .config(config)
                .atBootstrap(() -> steps.add("start"))
                .atTerminate((words, status) -> steps.add("end"))
                .build();
        StringWriter errors = new StringWriter();

        int status = kernel.handle(List.of("x"), sink(), new PrintWriter(errors));
        kernel.terminate(List.of("x"), status);

        assertEquals(1, status);
        assertEquals(line + EOL, errors.toString());
        assertEquals(List.of(), steps);
        assertSettings(kernel, 16, 30, 3);
    }

    private static void assertSettings(CommandKernel kernel, int depth, int timeout, int tries) {
        assertEquals(
                List.of(depth, Duration.ofSeconds(timeout), tries),
                List.of(kernel.maxCallDepth(), kernel.stopTimeout(), kernel.questionTries()));
    }

    private static ConfigSource source(Map<String, ?> tree) {
        return new MapConfigSource(ConfigValues.copyTree(tree), "");
    }

    private static ConfigSource application(int depth, int timeout, int tries) {
        return source(Map.of("console", Map.of(
                "max_call_depth", depth, "stop_timeout", timeout, "question_tries", tries)));
    }

    private static ConfigSource environment(int depth, int timeout, int tries) {
        return source(Map.of(
                "CONSOLE_MAX_CALL_DEPTH", String.valueOf(depth),
                "CONSOLE_STOP_TIMEOUT", String.valueOf(timeout),
                "CONSOLE_QUESTION_TRIES", String.valueOf(tries)));
    }

    private static ConfigFile fileOf(AtomicInteger depth) {
        return new ConfigFile() {
            @Override
            public String key() {
                return "console";
            }

            @Override
            public Map<String, Object> values(ConfigSource env) {
                return Map.of("max_call_depth", depth.get());
            }
        };
    }

    private static PrintWriter sink() {
        return new PrintWriter(new StringWriter());
    }
}
