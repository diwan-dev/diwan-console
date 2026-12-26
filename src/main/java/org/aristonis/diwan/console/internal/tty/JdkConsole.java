// --- about start ---
// desc: The JDK 22 to 24 console rule: tells when the console of the JVM may stand for a terminal
//   that is not there, and sets the property that prevents it.
// outline: JdkConsole, isStandIn, needsSetting, prepare
// --- about end ---
package org.aristonis.diwan.console.internal.tty;

import java.util.function.Function;

/**
 * The console rule of JDK 22 to 24. These versions give a console even without a terminal, unless
 * the system property {@code jdk.console} is {@code java.base} before the console is first asked
 * for.
 *
 * <p>A {@code java.specification.version} that is {@code null} or no whole number, as on Android,
 * is none of these versions.
 */
public final class JdkConsole {

    private static final String VERSION_PROPERTY = "java.specification.version";
    private static final String CONSOLE_PROPERTY = "jdk.console";
    private static final String TERMINAL_ONLY_CONSOLE = "java.base";
    private static final int FIRST_AFFECTED_VERSION = 22;
    private static final int LAST_AFFECTED_VERSION = 24;

    private JdkConsole() {
    }

    /**
     * Tells whether a console of this JVM may stand for a terminal that is not there.
     *
     * @param property the lookup of a system property, which gives {@code null} for an unset one
     * @return {@code true} on JDK 22 to 24 when {@code jdk.console} is not {@code java.base}
     * @throws NullPointerException if {@code property} is {@code null}
     */
    public static boolean isStandIn(Function<String, String> property) {
        return isAffected(property)
                && !TERMINAL_ONLY_CONSOLE.equals(property.apply(CONSOLE_PROPERTY));
    }

    /**
     * Tells whether {@code jdk.console} has to be set for this JVM. A value that is already set is
     * the choice of whoever started the JVM and stays.
     *
     * @param property the lookup of a system property, which gives {@code null} for an unset one
     * @return {@code true} on JDK 22 to 24 when {@code jdk.console} is not set
     * @throws NullPointerException if {@code property} is {@code null}
     */
    public static boolean needsSetting(Function<String, String> property) {
        return isAffected(property) && property.apply(CONSOLE_PROPERTY) == null;
    }

    /**
     * Sets {@code jdk.console} to {@code java.base} when this JVM needs it. It changes the whole
     * JVM, so only the owner of the process calls it, before the console is first asked for.
     */
    public static void prepare() {
        if (needsSetting(System::getProperty)) {
            System.setProperty(CONSOLE_PROPERTY, TERMINAL_ONLY_CONSOLE);
        }
    }

    private static boolean isAffected(Function<String, String> property) {
        try {
            int version = Integer.parseInt(property.apply(VERSION_PROPERTY));
            return version >= FIRST_AFFECTED_VERSION && version <= LAST_AFFECTED_VERSION;
        } catch (NumberFormatException notAWholeNumber) {
            return false;
        }
    }
}
