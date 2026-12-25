// --- about start ---
// desc: Test helper that lists the main source files and reads their package and import lines.
// outline: MainSources, root, javaFiles, declaredPackage
// --- about end ---
package org.aristonis.diwan.console;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * Gives the tests one shared way to find and read the main source tree.
 */
public final class MainSources {

    private static final String SOURCES_PROPERTY = "diwan.console.mainSources";
    private static final String PACKAGE_PREFIX = "package ";
    private static final String MODULE_INFO_FILE = "module-info.java";

    private MainSources() {
    }

    /**
     * Reads the main source folder from the build.
     *
     * @return the folder that holds the main Java sources
     * @throws IllegalStateException when the build did not set the source folder property
     */
    public static Path root() {
        String value = System.getProperty(SOURCES_PROPERTY);
        if (value == null || value.isBlank()) {
            throw new IllegalStateException(
                    "System property " + SOURCES_PROPERTY + " is missing; set it in the build");
        }
        return Path.of(value);
    }

    /**
     * Lists every main Java file except the module descriptor.
     *
     * @return the Java files under the main source folder
     * @throws IOException when the folder cannot be read
     */
    static List<Path> javaFiles() throws IOException {
        try (Stream<Path> walk = Files.walk(root())) {
            return walk.filter(path -> path.toString().endsWith(".java"))
                    .filter(path -> !path.getFileName().toString().equals(MODULE_INFO_FILE))
                    .collect(Collectors.toList());
        }
    }

    /**
     * Reads the package a file declares.
     *
     * @param file the Java file to read
     * @return the declared package, or an empty string when the file declares none
     * @throws IOException when the file cannot be read
     */
    static String declaredPackage(Path file) throws IOException {
        for (String line : Files.readAllLines(file)) {
            String trimmed = line.trim();
            if (trimmed.startsWith(PACKAGE_PREFIX)) {
                return trimmed.substring(PACKAGE_PREFIX.length()).replace(";", "").trim();
            }
        }
        return "";
    }
}
