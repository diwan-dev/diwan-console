// --- about start ---
// desc: Tests the module descriptor: exported packages and required modules.
// --- about end ---
package org.aristonis.diwan.console;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.io.InputStream;
import java.lang.module.ModuleDescriptor;
import java.net.URL;
import java.util.Enumeration;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;
import org.junit.jupiter.api.Test;

class ModuleDescriptorTest {

    private static final String MODULE_NAME = "org.aristonis.diwan.console";
    private static final String INPUT_PACKAGE = MODULE_NAME + ".input";
    private static final String EXCEPTION_PACKAGE = MODULE_NAME + ".exception";
    private static final String TERMINAL_PACKAGE = MODULE_NAME + ".terminal";
    private static final String CONFIG_PACKAGE = MODULE_NAME + ".config";
    private static final String INTERNAL_PACKAGE = MODULE_NAME + ".internal";
    private static final String DESCRIPTOR_FILE = "module-info.class";
    private static final String JAVA_BASE_MODULE = "java.base";
    private static final String LOGGING_MODULE = "java.logging";
    private static final String CONTRACTS_MODULE = "org.aristonis.diwan.contracts";

    @Test
    void descriptorNamesTheConsoleModule() throws Exception {
        ModuleDescriptor descriptor = readOwnDescriptor();

        String name = descriptor.name();

        assertEquals(MODULE_NAME, name);
    }

    @Test
    void moduleExportsOnlyTheFivePublicPackagesUnqualified() throws Exception {
        ModuleDescriptor descriptor = readOwnDescriptor();

        Set<ModuleDescriptor.Exports> exports = descriptor.exports();
        Set<String> exported = exports.stream()
                .map(ModuleDescriptor.Exports::source)
                .collect(Collectors.toSet());

        assertEquals(Set.of(MODULE_NAME, INPUT_PACKAGE, EXCEPTION_PACKAGE, TERMINAL_PACKAGE,
                CONFIG_PACKAGE), exported);
        assertTrue(exported.stream().noneMatch(name -> name.startsWith(INTERNAL_PACKAGE)));
        assertTrue(exports.stream().noneMatch(ModuleDescriptor.Exports::isQualified));
    }

    @Test
    void moduleRequiresOnlyJavaBaseLoggingAndContracts() throws Exception {
        ModuleDescriptor descriptor = readOwnDescriptor();

        Set<String> required = descriptor.requires().stream()
                .map(ModuleDescriptor.Requires::name)
                .collect(Collectors.toSet());

        assertEquals(Set.of(JAVA_BASE_MODULE, LOGGING_MODULE, CONTRACTS_MODULE), required);
    }

    @Test
    void contractsRequirementIsTransitive() throws Exception {
        ModuleDescriptor descriptor = readOwnDescriptor();

        Optional<ModuleDescriptor.Requires> contracts = descriptor.requires().stream()
                .filter(requires -> requires.name().equals(CONTRACTS_MODULE))
                .findFirst();

        assertTrue(contracts.isPresent());
        assertTrue(contracts.get().modifiers()
                .contains(ModuleDescriptor.Requires.Modifier.TRANSITIVE));
    }

    @Test
    void loggingRequirementIsNotTransitive() throws Exception {
        ModuleDescriptor descriptor = readOwnDescriptor();

        Optional<ModuleDescriptor.Requires> logging = descriptor.requires().stream()
                .filter(requires -> requires.name().equals(LOGGING_MODULE))
                .findFirst();

        assertTrue(logging.isPresent());
        assertFalse(logging.get().modifiers()
                .contains(ModuleDescriptor.Requires.Modifier.TRANSITIVE));
    }

    // Read from the compiled descriptor and not from Class.getModule(), which gives the unnamed
    // module when tests run on the class path.
    private static ModuleDescriptor readOwnDescriptor() throws IOException {
        ClassLoader loader = ModuleDescriptorTest.class.getClassLoader();
        Enumeration<URL> found = loader.getResources(DESCRIPTOR_FILE);
        while (found.hasMoreElements()) {
            try (InputStream in = found.nextElement().openStream()) {
                ModuleDescriptor descriptor = ModuleDescriptor.read(in);
                if (descriptor.name().equals(MODULE_NAME)) {
                    return descriptor;
                }
            }
        }
        throw new IllegalStateException(DESCRIPTOR_FILE + " of " + MODULE_NAME + " not found");
    }
}
