// --- about start ---
// desc: Error for a setting outside its range or a config file with another top key (code
//   INVALID_CONFIG).
// outline: DiwanConsoleConfigException (key)
// --- about end ---
package org.aristonis.diwan.console.exception;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;
import org.aristonis.diwan.console.DiwanConsoleErrorCode;
import org.aristonis.diwan.console.DiwanConsoleException;

/**
 * A setting of the package is outside its allowed range, or a config file has another top key
 * than {@code console}.
 *
 * <p>Carries {@link DiwanConsoleErrorCode#INVALID_CONFIG}; the context key {@code key} holds
 * what {@link #key()} returns: the full config key, such as {@code console.stop_timeout}, or
 * {@code console} for a config file with another top key. Neither the message nor the context
 * holds the value that was read, and there is no cause.
 */
public final class DiwanConsoleConfigException extends DiwanConsoleException {

    private static final long serialVersionUID = 1L;

    private static final String KEY = "key";

    /**
     * Creates the error for a config key.
     *
     * @param key the full config key that is wrong
     * @throws NullPointerException if {@code key} is {@code null}
     */
    public DiwanConsoleConfigException(String key) {
        super(DiwanConsoleErrorCode.INVALID_CONFIG, messageOf(key), contextOf(key));
    }

    /**
     * Returns the config key that is wrong.
     *
     * @return the full config key
     */
    public String key() {
        return (String) context().get(KEY);
    }

    private static String messageOf(String key) {
        Objects.requireNonNull(key, KEY);
        return "config [" + key + "] is out of range, or the config file has another top key";
    }

    private static Map<String, Object> contextOf(String key) {
        Map<String, Object> map = new LinkedHashMap<>();
        map.put(KEY, key);
        return map;
    }
}
