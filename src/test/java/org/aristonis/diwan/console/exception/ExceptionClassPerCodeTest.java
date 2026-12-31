// --- about start ---
// desc: Tests that every DiwanConsoleErrorCode constant has exactly one exception class in this
//   package.
// outline: ExceptionClassPerCodeTest
// --- about end ---
package org.aristonis.diwan.console.exception;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.lang.reflect.Constructor;
import java.lang.reflect.Modifier;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.EnumMap;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import org.aristonis.diwan.console.DiwanConsoleErrorCode;
import org.aristonis.diwan.console.DiwanConsoleException;
import org.aristonis.diwan.console.MainSources;
import org.junit.jupiter.api.Test;

class ExceptionClassPerCodeTest {

    private static final Map<DiwanConsoleErrorCode, Class<? extends DiwanConsoleException>>
            CLASS_OF_CODE = new EnumMap<>(DiwanConsoleErrorCode.class);

    static {
        CLASS_OF_CODE.put(
                DiwanConsoleErrorCode.WRONG_INPUT, DiwanConsoleWrongInputException.class);
        CLASS_OF_CODE.put(
                DiwanConsoleErrorCode.BAD_DEFINITION, DiwanConsoleBadDefinitionException.class);
        CLASS_OF_CODE.put(
                DiwanConsoleErrorCode.COMMAND_FAILED, DiwanConsoleCommandFailedException.class);
        CLASS_OF_CODE.put(
                DiwanConsoleErrorCode.UNKNOWN_COMMAND,
                DiwanConsoleUnknownCommandException.class);
        CLASS_OF_CODE.put(
                DiwanConsoleErrorCode.CONTESTED_COMMAND,
                DiwanConsoleContestedCommandException.class);
        CLASS_OF_CODE.put(
                DiwanConsoleErrorCode.CALL_TOO_DEEP, DiwanConsoleCallTooDeepException.class);
        CLASS_OF_CODE.put(
                DiwanConsoleErrorCode.REENTRANT_BOOTSTRAP,
                DiwanConsoleReentrantBootstrapException.class);
        CLASS_OF_CODE.put(
                DiwanConsoleErrorCode.NO_ANSWER, DiwanConsoleNoAnswerException.class);
        CLASS_OF_CODE.put(
                DiwanConsoleErrorCode.INVALID_CONFIG, DiwanConsoleConfigException.class);
        CLASS_OF_CODE.put(
                DiwanConsoleErrorCode.HOOK_MISUSE, DiwanConsoleHookMisuseException.class);
    }

    @Test
    void everyCodeHasItsOwnClass() {
        assertEquals(Set.of(DiwanConsoleErrorCode.values()), CLASS_OF_CODE.keySet());
        assertEquals(CLASS_OF_CODE.size(), Set.copyOf(CLASS_OF_CODE.values()).size());
    }

    @Test
    void everyClassIsPublicFinalWithOnePublicConstructorThatTakesNoCause() {
        for (Class<? extends DiwanConsoleException> type : CLASS_OF_CODE.values()) {
            assertTrue(Modifier.isPublic(type.getModifiers()), type.getName());
            assertTrue(Modifier.isFinal(type.getModifiers()), type.getName());
            Constructor<?>[] constructors = type.getConstructors();
            assertEquals(1, constructors.length, type.getName());
            assertFalse(
                    Arrays.asList(constructors[0].getParameterTypes()).contains(Throwable.class),
                    type.getName());
        }
    }

    @Test
    void noClassAddsAnInstanceField() {
        for (Class<? extends DiwanConsoleException> type : CLASS_OF_CODE.values()) {
            assertEquals(
                    0,
                    Arrays.stream(type.getDeclaredFields())
                            // Coverage tools add synthetic fields; only written fields count.
                            .filter(field -> !field.isSynthetic())
                            .filter(field -> !Modifier.isStatic(field.getModifiers()))
                            .count(),
                    type.getName());
        }
    }

    @Test
    void theExceptionFolderHoldsTheMappedClassesAndFourReasons() throws IOException {
        Path folder =
                MainSources.root()
                        .resolve(
                                DiwanConsoleWrongInputException.class
                                        .getPackageName()
                                        .replace('.', '/'));
        Set<String> found;
        try (Stream<Path> files = Files.list(folder)) {
            found =
                    files.map(path -> path.getFileName().toString())
                            .filter(name -> !name.equals("package-info.java"))
                            .map(name -> name.replace(".java", ""))
                            .collect(Collectors.toCollection(TreeSet::new));
        }

        assertEquals(
                Set.of(
                        "BadDefinitionReason",
                        "DiwanConsoleBadDefinitionException",
                        "DiwanConsoleCallTooDeepException",
                        "DiwanConsoleCommandFailedException",
                        "DiwanConsoleConfigException",
                        "DiwanConsoleContestedCommandException",
                        "DiwanConsoleHookMisuseException",
                        "DiwanConsoleNoAnswerException",
                        "DiwanConsoleReentrantBootstrapException",
                        "DiwanConsoleUnknownCommandException",
                        "DiwanConsoleWrongInputException",
                        "NoAnswerReason",
                        "UnknownCommandReason",
                        "WrongInputReason"),
                found);
    }
}
