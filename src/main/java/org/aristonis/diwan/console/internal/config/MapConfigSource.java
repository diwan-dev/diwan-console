// --- about start ---
// desc: A read-only ConfigSource over an already copied map of config values.
// outline: MapConfigSource, get, keys, prefix, snapshot, nodeAt, childOf
// --- about end ---
package org.aristonis.diwan.console.internal.config;

import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeSet;
import org.aristonis.diwan.contracts.config.ConfigKeys;
import org.aristonis.diwan.contracts.config.ConfigSource;
import org.aristonis.diwan.contracts.config.ConfigValues;

/**
 * A {@link ConfigSource} that walks a nested map of config values.
 *
 * <p>The map is neither copied nor wrapped: the caller passes one that is already checked and
 * unmodifiable at every level, so the source and its snapshots are safe to share between threads.
 */
public final class MapConfigSource implements ConfigSource {

    private final Map<String, Object> copied;
    private final String prefix;

    /**
     * Creates the source.
     *
     * @param copied the copied, unmodifiable map, never {@code null}
     * @param prefix the prefix every key is read under, {@code ""} for the whole map
     */
    public MapConfigSource(Map<String, Object> copied, String prefix) {
        this.copied = copied;
        this.prefix = prefix;
    }

    @Override
    public Optional<String> get(String key) {
        String fullKey = ConfigKeys.join(prefix, key);
        ConfigKeys.requireKey(fullKey, maxKeyDepth());
        Object node = nodeAt(fullKey);
        if (node == null || node instanceof Map || node instanceof List) {
            return Optional.empty();
        }
        return Optional.of(ConfigValues.nativeText(fullKey, node));
    }

    @Override
    public Set<String> keys(String childPrefix) {
        String fullPrefix = ConfigKeys.joinPrefix(prefix, childPrefix);
        ConfigKeys.requirePrefix(fullPrefix, maxKeyDepth());
        Object node = fullPrefix.isEmpty() ? copied : nodeAt(fullPrefix);
        Set<String> names = new TreeSet<>();
        if (node instanceof Map<?, ?> map) {
            for (Object name : map.keySet()) {
                names.add((String) name);
            }
        } else if (node instanceof List<?> list) {
            for (int index = 0; index < list.size(); index++) {
                names.add(Integer.toString(index));
            }
        }
        return Collections.unmodifiableSet(names);
    }

    @Override
    public String prefix() {
        return prefix;
    }

    @Override
    public ConfigSource snapshot(String childPrefix) {
        String fullPrefix = ConfigKeys.joinPrefix(prefix, childPrefix);
        ConfigKeys.requirePrefix(fullPrefix, maxKeyDepth());
        return new MapConfigSource(copied, fullPrefix);
    }

    private Object nodeAt(String fullKey) {
        Object node = copied;
        for (String segment : ConfigKeys.segments(fullKey)) {
            node = childOf(node, segment);
        }
        return node;
    }

    private static Object childOf(Object node, String segment) {
        if (node instanceof Map<?, ?> map) {
            return map.get(segment);
        }
        if (node instanceof List<?> list) {
            // Compared as text, so "01" or "+1" names no element.
            for (int index = 0; index < list.size(); index++) {
                if (Integer.toString(index).equals(segment)) {
                    return list.get(index);
                }
            }
        }
        return null;
    }
}
