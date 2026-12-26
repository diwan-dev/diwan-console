// --- about start ---
// desc: The config definition of diwan-console: every setting and default under the key console.
// outline: ConsoleConfigFile, key, values
// --- about end ---
package org.aristonis.diwan.console.config;

import java.util.LinkedHashMap;
import java.util.Map;
import org.aristonis.diwan.contracts.config.ConfigFile;
import org.aristonis.diwan.contracts.config.ConfigSource;
import org.aristonis.diwan.contracts.config.exception.DiwanContractsConfigValueInvalidException;

/**
 * The config definition of diwan-console: every key the package reads, with its default, under
 * the top key {@code console}.
 *
 * <p>It holds three settings, each a whole number:
 *
 * <ul>
 *   <li>{@code max_call_depth}, how many levels of commands may call each other, the first one
 *       counted: at least 1, read from {@code CONSOLE_MAX_CALL_DEPTH}, {@code 16} when that name
 *       is absent;
 *   <li>{@code stop_timeout}, how many seconds a stop waits for a command: at least 0, where 0
 *       means no wait, read from {@code CONSOLE_STOP_TIMEOUT}, {@code 30} when that name is
 *       absent;
 *   <li>{@code question_tries}, how many answers one question takes before it is given up: at
 *       least 1, read from {@code CONSOLE_QUESTION_TRIES}, {@code 3} when that name is absent.
 * </ul>
 *
 * <p>The kernel checks the ranges when it boots, not this class. An application changes a default
 * by copying this class into its own config package.
 *
 * <p>Thread safety: the class holds no state, so any number of threads can use one instance.
 */
public class ConsoleConfigFile implements ConfigFile {

    /** Creates the config file. */
    public ConsoleConfigFile() {
    }

    /**
     * Returns the top key of this file.
     *
     * @return the key {@code console}
     */
    @Override
    public String key() {
        return "console";
    }

    /**
     * Returns the values of this file, with every setting read from the environment.
     *
     * @param env the source the environment names are read from
     * @return a new mutable map that holds {@code max_call_depth}, {@code stop_timeout} and
     *     {@code question_tries}, in that order
     * @throws NullPointerException if {@code env} is {@code null}
     * @throws DiwanContractsConfigValueInvalidException if the environment holds a text that is
     *     not a whole number
     */
    @Override
    public Map<String, Object> values(ConfigSource env) {
        Map<String, Object> values = new LinkedHashMap<>();
        values.put("max_call_depth", env.getInt("CONSOLE_MAX_CALL_DEPTH").orElse(16));
        values.put("stop_timeout", env.getInt("CONSOLE_STOP_TIMEOUT").orElse(30));
        values.put("question_tries", env.getInt("CONSOLE_QUESTION_TRIES").orElse(3));
        return values;
    }
}
