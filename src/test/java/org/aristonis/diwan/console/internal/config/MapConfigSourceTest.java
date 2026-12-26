// --- about start ---
// desc: Tests the source over a copied config map: the contract rules, and the stored nulls,
//   maps, lists and native values the contract kit cannot build.
// outline: MapConfigSourceTest
// --- about end ---
package org.aristonis.diwan.console.internal.config;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeMap;
import java.util.stream.Stream;
import org.aristonis.diwan.contracts.config.ConfigKeys;
import org.aristonis.diwan.contracts.config.ConfigSource;
import org.aristonis.diwan.contracts.config.ConfigValues;
import org.aristonis.diwan.contracts.testing.ContractCheck;
import org.aristonis.diwan.contracts.testing.config.ConfigSourceContract;
import org.junit.jupiter.api.DynamicTest;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestFactory;
import org.junit.jupiter.api.parallel.Isolated;

// Isolated because one check of the contract kit sets the JVM default locale.
@Isolated
class MapConfigSourceTest {

    private enum Mode {
        FAST;

        @Override
        public String toString() {
            return "quick";
        }
    }

    private static ConfigSource source(Map<String, ?> tree) {
        return new MapConfigSource(ConfigValues.copyTree(tree), "");
    }

    @SuppressWarnings("unchecked")
    private static ConfigSource fromFlatKeys(Map<String, String> flat) {
        Map<String, Object> root = new LinkedHashMap<>();
        new TreeMap<>(flat).forEach((key, value) -> {
            List<String> segments = ConfigKeys.segments(key);
            Map<String, Object> branch = root;
            for (String segment : segments.subList(0, segments.size() - 1)) {
                if (!(branch.get(segment) instanceof Map)) {
                    branch.put(segment, new LinkedHashMap<String, Object>());
                }
                branch = (Map<String, Object>) branch.get(segment);
            }
            branch.put(segments.get(segments.size() - 1), value);
        });
        return source(root);
    }

    @TestFactory
    Stream<DynamicTest> passesTheSourceContract() {
        List<ContractCheck> checks = new ArrayList<>(
                new ConfigSourceContract(MapConfigSourceTest::fromFlatKeys).checks());
        // Both put a value and children under one key, which a nested map cannot hold. The
        // contract asks for that shape only of a source built from flat keys.
        for (String name : List.of(
                "source.shape.valueAndChildren", "source.shape.snapshotKeepsParentValue")) {
            assertTrue(checks.removeIf(check -> check.name().equals(name)), name);
        }
        return checks.stream()
                .map(check -> DynamicTest.dynamicTest(check.name(), check::run));
    }

    @Test
    void listsAStoredNullButReadsItAsEmpty() {
        ConfigSource source = source(
                Collections.singletonMap("a", Collections.singletonMap("b", null)));

        assertEquals(Set.of("b"), source.keys("a"));
        assertEquals(Optional.empty(), source.get("a.b"));
    }

    @Test
    void readsAMapAndAListAsEmpty() {
        ConfigSource source = source(
                Map.of("group", Map.of("b", "1"), "list", List.of("x", "y")));

        assertEquals(Optional.empty(), source.get("group"));
        assertEquals(Optional.empty(), source.get("list"));
    }

    @Test
    void readsAListElementOnlyByItsPlainIndex() {
        ConfigSource source = source(Map.of("hosts", List.of("first", "second")));

        assertEquals(Set.of("0", "1"), source.keys("hosts"));
        assertEquals(Optional.of("second"), source.get("hosts.1"));
        for (String key : List.of("hosts.01", "hosts.+1", "hosts.2", "hosts.x", "hosts.1.a")) {
            assertEquals(Optional.empty(), source.get(key), key);
        }
        assertEquals(List.of("first", "second"), source.getStringList("hosts"));
    }

    @Test
    void readsAnEnumByItsNameAndNotItsStringForm() {
        ConfigSource source = source(Map.of("mode", Mode.FAST));

        assertEquals(Optional.of("FAST"), source.get("mode"));
    }
}
