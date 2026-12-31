// --- about start ---
// desc: Tests that no main file names a platform class, the operating system or a JDK internal.
// outline: codeOf, refusedWordsIn
// --- about end ---
package org.aristonis.diwan.console;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Collectors;
import org.junit.jupiter.api.Test;

/**
 * Guards the rule that the library is the same on every platform: no Android, servlet or desktop
 * class, no branch on the name of the operating system and no class internal to the JDK. A
 * behaviour test on one JDK cannot see such a use.
 */
class PlatformNeutralGuardTest {

    private static final List<String> REFUSED = List.of("android.", "androidx.", "jakarta.",
            "javax.servlet", "java.awt", "javax.swing", "os.name", "sun.misc", "jdk.internal");

    private static String codeOf(List<String> lines) {
        return lines.stream()
                .map(String::strip)
                .filter(line -> !line.startsWith("*") && !line.startsWith("/*")
                        && !line.startsWith("//"))
                .collect(Collectors.joining("\n"));
    }

    private static List<String> refusedWordsIn(List<String> lines) {
        String code = codeOf(lines);
        return REFUSED.stream().filter(code::contains).collect(Collectors.toList());
    }

    @Test
    void noMainFileNamesAPlatformClass() throws IOException {
        List<Path> files = MainSources.javaFiles();
        List<String> offences = new ArrayList<>();
        for (Path file : files) {
            refusedWordsIn(Files.readAllLines(file))
                    .forEach(word -> offences.add(file.getFileName() + ": " + word));
        }

        assertFalse(files.isEmpty(), "no main file found");
        assertEquals(List.of(), offences);
    }

    @Test
    void aPlatformClassInCodeIsReported() {
        List<String> lines = List.of("package a;", "import sun.misc.Signal;");

        assertEquals(List.of("sun.misc"), refusedWordsIn(lines));
    }

    @Test
    void aPlatformClassInACommentIsNotReported() {
        List<String> lines = List.of("/**", " * Not {@code sun.misc.Signal}.", " */", "class A {}");

        assertEquals(List.of(), refusedWordsIn(lines));
    }
}
