// --- about start ---
// desc: Tests JdkConsole: which JDK versions and jdk.console values give a stand-in console or
//   need the property set.
// outline: JdkConsoleTest
// --- about end ---
package org.aristonis.diwan.console.internal.tty;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeFalse;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import org.junit.jupiter.api.Test;

class JdkConsoleTest {

    private static Function<String, String> jvm(String version, String console) {
        Map<String, String> properties = new HashMap<>();
        properties.put("java.specification.version", version);
        properties.put("jdk.console", console);
        return properties::get;
    }

    @Test
    void jdk22To24WithoutTheBaseConsoleHasAStandIn() {
        for (String version : List.of("22", "23", "24")) {
            assertTrue(JdkConsole.isStandIn(jvm(version, null)), version);
            assertTrue(JdkConsole.isStandIn(jvm(version, "jdk.internal.le")), version);
        }
    }

    @Test
    void theBaseConsoleIsNoStandIn() {
        assertFalse(JdkConsole.isStandIn(jvm("23", "java.base")));
    }

    @Test
    void otherVersionsHaveNoStandIn() {
        for (String version : List.of("17", "21", "25", "0.9", "1.8")) {
            assertFalse(JdkConsole.isStandIn(jvm(version, null)), version);
            assertFalse(JdkConsole.needsSetting(jvm(version, null)), version);
        }
    }

    @Test
    void anUnknownVersionHasNoStandIn() {
        assertFalse(JdkConsole.isStandIn(jvm(null, null)));
        assertFalse(JdkConsole.needsSetting(jvm(null, null)));
    }

    @Test
    void thePropertyIsNeededOnlyWhenItIsNotSet() {
        assertTrue(JdkConsole.needsSetting(jvm("22", null)));
        assertFalse(JdkConsole.needsSetting(jvm("22", "java.base")));
        assertFalse(JdkConsole.needsSetting(jvm("22", "jdk.internal.le")));
    }

    @Test
    void preparingAnUnaffectedJdkSetsNothing() {
        assumeFalse(JdkConsole.needsSetting(System::getProperty));
        String before = System.getProperty("jdk.console");

        JdkConsole.prepare();

        assertEquals(before, System.getProperty("jdk.console"));
    }
}
