// --- about start ---
// desc: The three settings of one kernel: read and checked on load, the defaults until then.
// outline: Settings (defaults, of, load, maxCallDepth, stopTimeout, questionTries), Values
// --- about end ---
package org.aristonis.diwan.console.internal.config;

import java.time.Duration;
import java.util.Collections;
import java.util.Map;
import java.util.Objects;
import java.util.function.Supplier;
import org.aristonis.diwan.console.CommandKernel;
import org.aristonis.diwan.console.exception.DiwanConsoleConfigException;
import org.aristonis.diwan.contracts.config.ConfigFile;
import org.aristonis.diwan.contracts.config.ConfigSource;
import org.aristonis.diwan.contracts.config.ConfigValues;
import org.aristonis.diwan.contracts.config.exception.DiwanContractsConfigValueInvalidException;
import org.aristonis.diwan.contracts.console.ConsoleKernel;

/**
 * The settings of one kernel. Creating an instance reads nothing: {@link #load()} reads and checks
 * them, so a bad value fails a start step and not the code that builds the kernel.
 *
 * <p>Until a load succeeds, the settings are the defaults.
 *
 * <p>Thread safety: the three values change together, so a reader never sees a value of a load
 * that was refused.
 */
public final class Settings {

    private static final String FILE_KEY = "console";
    private static final String MAX_CALL_DEPTH_KEY = "console.max_call_depth";
    private static final String STOP_TIMEOUT_KEY = "console.stop_timeout";
    private static final String QUESTION_TRIES_KEY = "console.question_tries";

    private static final Values DEFAULTS = new Values(
            ConsoleKernel.DEFAULT_MAX_CALL_DEPTH,
            CommandKernel.DEFAULT_STOP_TIMEOUT,
            CommandKernel.DEFAULT_QUESTION_TRIES);

    // Null when nothing was configured.
    private final Supplier<ConfigSource> source;
    private volatile Values current = DEFAULTS;

    private Settings(Supplier<ConfigSource> source) {
        this.source = source;
    }

    /**
     * Returns the settings of a kernel that nobody configured.
     *
     * @return new settings that stay at the defaults
     */
    public static Settings defaults() {
        return new Settings(null);
    }

    /**
     * Returns settings read from the configuration of an application.
     *
     * @param config the source that holds the keys under {@code console}
     * @return new settings, not loaded yet
     * @throws NullPointerException if {@code config} is {@code null}
     */
    public static Settings of(ConfigSource config) {
        Objects.requireNonNull(config, "config");
        return new Settings(() -> config);
    }

    /**
     * Returns settings read from a config file and the environment.
     *
     * @param file the config file, whose top key must be {@code console}
     * @param env the source the file reads its environment names from
     * @return new settings, not loaded yet
     * @throws NullPointerException if an argument is {@code null}
     */
    public static Settings of(ConfigFile file, ConfigSource env) {
        Objects.requireNonNull(file, "file");
        Objects.requireNonNull(env, "env");
        return new Settings(() -> sourceOf(file, env));
    }

    /**
     * Reads and checks the three settings, and takes them only when all three pass.
     *
     * @throws DiwanConsoleConfigException if a value is out of range, or the config file has
     *     another top key
     * @throws org.aristonis.diwan.contracts.config.DiwanContractsConfigException if a value has
     *     the wrong form or is a group or a list that is not empty; the errors of the file and the
     *     sources pass through
     */
    public void load() {
        if (source == null) {
            return;
        }
        ConfigSource config = source.get().snapshot("");
        current = new Values(
                read(config, MAX_CALL_DEPTH_KEY, DEFAULTS.maxCallDepth, 1),
                Duration.ofSeconds(read(
                        config, STOP_TIMEOUT_KEY, (int) DEFAULTS.stopTimeout.getSeconds(), 0)),
                read(config, QUESTION_TRIES_KEY, DEFAULTS.questionTries, 1));
    }

    /**
     * Returns how many levels of commands may call each other.
     *
     * @return at least 1
     */
    public int maxCallDepth() {
        return current.maxCallDepth;
    }

    /**
     * Returns how long a stop waits for a command.
     *
     * @return whole seconds, never negative, where zero means no wait
     */
    public Duration stopTimeout() {
        return current.stopTimeout;
    }

    /**
     * Returns how many answers one question takes before it is given up.
     *
     * @return at least 1
     */
    public int questionTries() {
        return current.questionTries;
    }

    private static ConfigSource sourceOf(ConfigFile file, ConfigSource env) {
        if (!FILE_KEY.equals(file.key())) {
            throw new DiwanConsoleConfigException(FILE_KEY);
        }
        Map<String, Object> values = Objects.requireNonNull(file.values(env), "values");
        // Copied under the top key, so an error names the full key.
        return new MapConfigSource(
                ConfigValues.copyTree(Collections.singletonMap(FILE_KEY, values)), "");
    }

    private static int read(ConfigSource config, String key, int fallback, int minimum) {
        // A source reads a group or a list as not set, which would hide a wrong value.
        if (!config.keys(key).isEmpty()) {
            throw new DiwanContractsConfigValueInvalidException(key, int.class);
        }
        int value = config.getInt(key).orElse(fallback);
        if (value < minimum) {
            throw new DiwanConsoleConfigException(key);
        }
        return value;
    }

    private static final class Values {

        private final int maxCallDepth;
        private final Duration stopTimeout;
        private final int questionTries;

        private Values(int maxCallDepth, Duration stopTimeout, int questionTries) {
            this.maxCallDepth = maxCallDepth;
            this.stopTimeout = stopTimeout;
            this.questionTries = questionTries;
        }
    }
}
