// --- about start ---
// desc: Tests the package layout of diwan-console: known packages, allowed edges and no cycle
//   apart from the root.
// outline: stripComments, literalEnd, importsOf, packageOf, graphOf, forbiddenEdges, withoutRoot,
//   findCycle
// --- about end ---
package org.aristonis.diwan.console;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.junit.jupiter.api.Test;

/**
 * Guards the layering of the main console packages. {@code ALLOWED_EDGES} holds what each package
 * may use; a package without an entry there, such as {@code config}, {@code internal.stop},
 * {@code internal.tty} or {@code internal.text}, may use no other console package. Among its
 * rules, {@code internal.token} never uses {@code internal.ask}, which implements an interface of
 * it, and {@code internal.ask} never uses the root.
 *
 * <p>The cycle check leaves the root out. The root holds the main types, the error code and the
 * base exception, so edges lead from the root to the other packages and from them back to the
 * root.
 *
 * <p>The graph is built from {@code import} statements only. A fully qualified {@code {@link}}
 * in a Javadoc, as in the root {@code package-info}, is documentation and never an edge, so
 * comments are removed before imports are read. Static and star imports count as edges.
 */
class PackageLayoutGuardTest {

    private static final String ROOT_PACKAGE = "org.aristonis.diwan.console";
    private static final String INTERNAL_PACKAGE = ROOT_PACKAGE + ".internal";
    private static final String EXCEPTION_PACKAGE = ROOT_PACKAGE + ".exception";
    private static final String INPUT_PACKAGE = ROOT_PACKAGE + ".input";
    private static final String TEXT_PACKAGE = INTERNAL_PACKAGE + ".text";
    private static final String TOKEN_PACKAGE = INTERNAL_PACKAGE + ".token";
    private static final String RUN_PACKAGE = INTERNAL_PACKAGE + ".run";
    private static final String KERNEL_PACKAGE = INTERNAL_PACKAGE + ".kernel";
    private static final String BUILTIN_PACKAGE = INTERNAL_PACKAGE + ".builtin";
    private static final String TERMINAL_PACKAGE = ROOT_PACKAGE + ".terminal";
    private static final String CONFIG_PACKAGE = ROOT_PACKAGE + ".config";
    private static final String ASK_PACKAGE = INTERNAL_PACKAGE + ".ask";
    private static final String STOP_PACKAGE = INTERNAL_PACKAGE + ".stop";
    private static final String STYLE_PACKAGE = INTERNAL_PACKAGE + ".style";
    private static final String SETTINGS_PACKAGE = INTERNAL_PACKAGE + ".config";
    private static final String TTY_PACKAGE = INTERNAL_PACKAGE + ".tty";
    private static final String OWN_PREFIX = ROOT_PACKAGE + ".";
    private static final String STAR_SUFFIX = ".*";
    private static final String PACKAGE_INFO_FILE = "package-info.java";
    private static final Set<String> KNOWN_PACKAGES = Set.of(ROOT_PACKAGE, INPUT_PACKAGE,
            EXCEPTION_PACKAGE, TERMINAL_PACKAGE, CONFIG_PACKAGE, INTERNAL_PACKAGE, TEXT_PACKAGE,
            TOKEN_PACKAGE, RUN_PACKAGE, KERNEL_PACKAGE, BUILTIN_PACKAGE, ASK_PACKAGE,
            STOP_PACKAGE, STYLE_PACKAGE, SETTINGS_PACKAGE, TTY_PACKAGE);
    private static final Map<String, Set<String>> ALLOWED_EDGES = Map.ofEntries(
            Map.entry(ROOT_PACKAGE, Set.of(INPUT_PACKAGE, EXCEPTION_PACKAGE, TERMINAL_PACKAGE,
                    TEXT_PACKAGE, TOKEN_PACKAGE, RUN_PACKAGE, KERNEL_PACKAGE, BUILTIN_PACKAGE,
                    ASK_PACKAGE, STOP_PACKAGE, STYLE_PACKAGE, SETTINGS_PACKAGE, TTY_PACKAGE)),
            Map.entry(INPUT_PACKAGE, Set.of(EXCEPTION_PACKAGE, TEXT_PACKAGE)),
            Map.entry(EXCEPTION_PACKAGE, Set.of(ROOT_PACKAGE)),
            Map.entry(TERMINAL_PACKAGE, Set.of(TTY_PACKAGE)),
            Map.entry(TOKEN_PACKAGE, Set.of(ROOT_PACKAGE, INPUT_PACKAGE, EXCEPTION_PACKAGE)),
            Map.entry(STYLE_PACKAGE, Set.of(TEXT_PACKAGE)),
            Map.entry(ASK_PACKAGE, Set.of(TERMINAL_PACKAGE, INPUT_PACKAGE, EXCEPTION_PACKAGE,
                    TEXT_PACKAGE, TOKEN_PACKAGE, STOP_PACKAGE)),
            Map.entry(SETTINGS_PACKAGE, Set.of(ROOT_PACKAGE, EXCEPTION_PACKAGE)),
            Map.entry(RUN_PACKAGE, Set.of(ROOT_PACKAGE, TOKEN_PACKAGE, TERMINAL_PACKAGE,
                    ASK_PACKAGE, STOP_PACKAGE)),
            Map.entry(KERNEL_PACKAGE, Set.of(ROOT_PACKAGE, EXCEPTION_PACKAGE, TEXT_PACKAGE,
                    TOKEN_PACKAGE, RUN_PACKAGE, TERMINAL_PACKAGE, ASK_PACKAGE, STOP_PACKAGE,
                    SETTINGS_PACKAGE)),
            Map.entry(BUILTIN_PACKAGE, Set.of(ROOT_PACKAGE, INPUT_PACKAGE, EXCEPTION_PACKAGE,
                    TEXT_PACKAGE, TOKEN_PACKAGE, KERNEL_PACKAGE)));
    private static final Pattern IMPORT_PATTERN =
            Pattern.compile("(?m)^[ \\t]*import\\s+(?:static\\s+)?([\\w.]+(?:\\.\\*)?)\\s*;");

    /** The graph of the real tree and the first file that caused each edge. */
    private record Scan(Map<String, Set<String>> graph, Map<String, String> origins,
            Map<String, Set<String>> filesByPackage) {
    }

    /**
     * Removes comments and skips string, char and text-block literals, so a comment opener inside
     * a literal cannot swallow the imports after it.
     */
    private static String stripComments(String source) {
        StringBuilder out = new StringBuilder(source.length());
        int i = 0;
        while (i < source.length()) {
            if (source.startsWith("//", i)) {
                while (i < source.length() && source.charAt(i) != '\n'
                        && source.charAt(i) != '\r') {
                    i++;
                }
            } else if (source.startsWith("/*", i)) {
                int end = source.indexOf("*/", i + 2);
                i = end < 0 ? source.length() : end + 2;
                out.append(' ');
            } else if (source.charAt(i) == '"' || source.charAt(i) == '\'') {
                i = literalEnd(source, i);
                out.append(' ');
            } else {
                out.append(source.charAt(i));
                i++;
            }
        }
        return out.toString();
    }

    /** Returns the index just after the string, char or text-block literal starting at start. */
    private static int literalEnd(String source, int start) {
        boolean isTextBlock = source.startsWith("\"\"\"", start);
        char quote = source.charAt(start);
        int i = start + (isTextBlock ? 3 : 1);
        while (i < source.length()) {
            char c = source.charAt(i);
            if (c == '\\') {
                i += 2;
            } else if (isTextBlock && source.startsWith("\"\"\"", i)) {
                return i + 3;
            } else if (!isTextBlock && c == quote) {
                return i + 1;
            } else if (!isTextBlock && (c == '\n' || c == '\r')) {
                return i;
            } else {
                i++;
            }
        }
        return source.length();
    }

    private static List<String> importsOf(String source) {
        List<String> targets = new ArrayList<>();
        Matcher matcher = IMPORT_PATTERN.matcher(stripComments(source));
        while (matcher.find()) {
            targets.add(matcher.group(1));
        }
        return targets;
    }

    /**
     * Maps an import target to its package: the leading segments before the first one that starts
     * with an upper-case letter, so a type, a nested type and a static member all fall away.
     */
    private static String packageOf(String target) {
        String name = target.endsWith(STAR_SUFFIX)
                ? target.substring(0, target.length() - STAR_SUFFIX.length()) : target;
        List<String> segments = new ArrayList<>();
        for (String segment : name.split(Pattern.quote("."))) {
            if (segment.isEmpty() || Character.isUpperCase(segment.charAt(0))) {
                break;
            }
            segments.add(segment);
        }
        return String.join(".", segments);
    }

    private static boolean isOwnImport(String target) {
        String name = target.endsWith(STAR_SUFFIX)
                ? target.substring(0, target.length() - STAR_SUFFIX.length()) : target;
        return name.equals(ROOT_PACKAGE) || name.startsWith(OWN_PREFIX);
    }

    private static Map<String, Set<String>> graphOf(String declaredPackage, List<String> targets,
            Map<String, Set<String>> graph) {
        Set<String> edges = graph.computeIfAbsent(declaredPackage, key -> new TreeSet<>());
        for (String target : targets) {
            if (isOwnImport(target) && !packageOf(target).equals(declaredPackage)) {
                edges.add(packageOf(target));
            }
        }
        return graph;
    }

    private static Scan scanMainSources() throws IOException {
        Map<String, Set<String>> graph = new TreeMap<>();
        Map<String, String> origins = new HashMap<>();
        Map<String, Set<String>> filesByPackage = new TreeMap<>();
        for (Path file : MainSources.javaFiles()) {
            String declared = MainSources.declaredPackage(file);
            String name = file.getFileName().toString();
            filesByPackage.computeIfAbsent(declared, key -> new TreeSet<>()).add(name);
            List<String> targets = importsOf(Files.readString(file));
            graphOf(declared, targets, graph);
            for (String target : targets) {
                if (isOwnImport(target)) {
                    origins.putIfAbsent(declared + " -> " + packageOf(target), name);
                }
            }
        }
        return new Scan(graph, origins, filesByPackage);
    }

    private static Set<String> nodesOf(Map<String, Set<String>> graph) {
        Set<String> nodes = new TreeSet<>(graph.keySet());
        graph.values().forEach(nodes::addAll);
        return nodes;
    }

    private static List<String> unknownPackages(Map<String, Set<String>> graph) {
        List<String> unknown = new ArrayList<>();
        for (String node : nodesOf(graph)) {
            if (!KNOWN_PACKAGES.contains(node)) {
                unknown.add(node);
            }
        }
        return unknown;
    }

    private static List<String> forbiddenEdges(Map<String, Set<String>> graph) {
        List<String> forbidden = new ArrayList<>();
        for (Map.Entry<String, Set<String>> entry : new TreeMap<>(graph).entrySet()) {
            Set<String> allowed = ALLOWED_EDGES.getOrDefault(entry.getKey(), Set.of());
            for (String target : entry.getValue()) {
                if (!allowed.contains(target)) {
                    forbidden.add(entry.getKey() + " -> " + target);
                }
            }
        }
        return forbidden;
    }

    /** Returns the graph without the root and without the edges that lead to it. */
    private static Map<String, Set<String>> withoutRoot(Map<String, Set<String>> graph) {
        Map<String, Set<String>> rest = new TreeMap<>();
        for (Map.Entry<String, Set<String>> entry : graph.entrySet()) {
            if (!entry.getKey().equals(ROOT_PACKAGE)) {
                Set<String> targets = new TreeSet<>(entry.getValue());
                targets.remove(ROOT_PACKAGE);
                rest.put(entry.getKey(), targets);
            }
        }
        return rest;
    }

    /** Finds a cycle with an iterative depth-first search, or returns an empty list. */
    private static List<String> findCycle(Map<String, Set<String>> graph) {
        Set<String> finished = new HashSet<>();
        for (String start : nodesOf(graph)) {
            if (finished.contains(start)) {
                continue;
            }
            List<String> path = new ArrayList<>();
            Deque<Iterator<String>> frames = new ArrayDeque<>();
            path.add(start);
            frames.push(graph.getOrDefault(start, Set.of()).iterator());
            while (!frames.isEmpty()) {
                if (!frames.peek().hasNext()) {
                    finished.add(path.remove(path.size() - 1));
                    frames.pop();
                    continue;
                }
                String next = frames.peek().next();
                int at = path.indexOf(next);
                if (at >= 0) {
                    List<String> cycle = new ArrayList<>(path.subList(at, path.size()));
                    cycle.add(next);
                    return cycle;
                }
                if (!finished.contains(next)) {
                    path.add(next);
                    frames.push(graph.getOrDefault(next, Set.of()).iterator());
                }
            }
        }
        return List.of();
    }

    private static Map<String, Set<String>> graph(String... edges) {
        Map<String, Set<String>> graph = new LinkedHashMap<>();
        for (String edge : edges) {
            int arrow = edge.indexOf(">");
            graph.computeIfAbsent(edge.substring(0, arrow), key -> new LinkedHashSet<>())
                    .add(edge.substring(arrow + 1));
        }
        return graph;
    }

    @Test
    void everyConsolePackageHasAPackageInfo() throws IOException {
        Map<String, Set<String>> files = scanMainSources().filesByPackage();

        for (String pkg : KNOWN_PACKAGES) {
            assertTrue(files.getOrDefault(pkg, Set.of()).contains(PACKAGE_INFO_FILE),
                    "no package-info.java found in " + pkg);
        }
    }

    @Test
    void everyConsoleImportMapsToAKnownPackage() throws IOException {
        Scan scan = scanMainSources();

        assertEquals(List.of(), unknownPackages(scan.graph()),
                "an import or declaration names a package outside the known ones");
        assertTrue(KNOWN_PACKAGES.containsAll(scan.filesByPackage().keySet()),
                "a file declares a package outside the known ones");
    }

    @Test
    void realPackagesDependOnlyInTheAllowedDirection() throws IOException {
        Scan scan = scanMainSources();

        List<String> described = new ArrayList<>();
        for (String edge : forbiddenEdges(scan.graph())) {
            described.add(edge + " (first in " + scan.origins().get(edge) + ")");
        }
        assertEquals(List.of(), described);
    }

    @Test
    void realPackagesFormNoCycleOnceTheRootIsLeftOut() throws IOException {
        Scan scan = scanMainSources();

        assertEquals(List.of(), findCycle(withoutRoot(scan.graph())));
    }

    @Test
    void everyAllowedEdgePassesAndCyclesOnlyThroughTheRoot() {
        Map<String, Set<String>> allowed = graph(
                ROOT_PACKAGE + ">" + INPUT_PACKAGE,
                ROOT_PACKAGE + ">" + EXCEPTION_PACKAGE,
                ROOT_PACKAGE + ">" + TEXT_PACKAGE,
                ROOT_PACKAGE + ">" + TOKEN_PACKAGE,
                ROOT_PACKAGE + ">" + RUN_PACKAGE,
                INPUT_PACKAGE + ">" + EXCEPTION_PACKAGE,
                INPUT_PACKAGE + ">" + TEXT_PACKAGE,
                TOKEN_PACKAGE + ">" + ROOT_PACKAGE,
                TOKEN_PACKAGE + ">" + INPUT_PACKAGE,
                TOKEN_PACKAGE + ">" + EXCEPTION_PACKAGE,
                RUN_PACKAGE + ">" + ROOT_PACKAGE,
                RUN_PACKAGE + ">" + TOKEN_PACKAGE,
                EXCEPTION_PACKAGE + ">" + ROOT_PACKAGE,
                ROOT_PACKAGE + ">" + KERNEL_PACKAGE,
                ROOT_PACKAGE + ">" + BUILTIN_PACKAGE,
                KERNEL_PACKAGE + ">" + ROOT_PACKAGE,
                KERNEL_PACKAGE + ">" + EXCEPTION_PACKAGE,
                KERNEL_PACKAGE + ">" + TEXT_PACKAGE,
                KERNEL_PACKAGE + ">" + TOKEN_PACKAGE,
                KERNEL_PACKAGE + ">" + RUN_PACKAGE,
                BUILTIN_PACKAGE + ">" + ROOT_PACKAGE,
                BUILTIN_PACKAGE + ">" + INPUT_PACKAGE,
                BUILTIN_PACKAGE + ">" + EXCEPTION_PACKAGE,
                BUILTIN_PACKAGE + ">" + TEXT_PACKAGE,
                BUILTIN_PACKAGE + ">" + TOKEN_PACKAGE,
                ROOT_PACKAGE + ">" + TERMINAL_PACKAGE,
                ROOT_PACKAGE + ">" + ASK_PACKAGE,
                ROOT_PACKAGE + ">" + STOP_PACKAGE,
                ROOT_PACKAGE + ">" + STYLE_PACKAGE,
                ROOT_PACKAGE + ">" + SETTINGS_PACKAGE,
                ROOT_PACKAGE + ">" + TTY_PACKAGE,
                TERMINAL_PACKAGE + ">" + TTY_PACKAGE,
                STYLE_PACKAGE + ">" + TEXT_PACKAGE,
                ASK_PACKAGE + ">" + TERMINAL_PACKAGE,
                ASK_PACKAGE + ">" + INPUT_PACKAGE,
                ASK_PACKAGE + ">" + EXCEPTION_PACKAGE,
                ASK_PACKAGE + ">" + TEXT_PACKAGE,
                ASK_PACKAGE + ">" + TOKEN_PACKAGE,
                ASK_PACKAGE + ">" + STOP_PACKAGE,
                SETTINGS_PACKAGE + ">" + ROOT_PACKAGE,
                SETTINGS_PACKAGE + ">" + EXCEPTION_PACKAGE,
                RUN_PACKAGE + ">" + TERMINAL_PACKAGE,
                RUN_PACKAGE + ">" + ASK_PACKAGE,
                RUN_PACKAGE + ">" + STOP_PACKAGE,
                KERNEL_PACKAGE + ">" + TERMINAL_PACKAGE,
                KERNEL_PACKAGE + ">" + ASK_PACKAGE,
                KERNEL_PACKAGE + ">" + STOP_PACKAGE,
                KERNEL_PACKAGE + ">" + SETTINGS_PACKAGE,
                BUILTIN_PACKAGE + ">" + KERNEL_PACKAGE);

        assertEquals(List.of(), forbiddenEdges(allowed));
        assertFalse(findCycle(allowed).isEmpty());
        assertEquals(List.of(), findCycle(withoutRoot(allowed)));
    }

    @Test
    void backEdgeFromExceptionToInputIsForbiddenAndFormsACycle() {
        Map<String, Set<String>> back = graph(
                INPUT_PACKAGE + ">" + EXCEPTION_PACKAGE,
                EXCEPTION_PACKAGE + ">" + INPUT_PACKAGE);

        assertEquals(List.of(EXCEPTION_PACKAGE + " -> " + INPUT_PACKAGE), forbiddenEdges(back));
        assertFalse(findCycle(withoutRoot(back)).isEmpty());
    }

    @Test
    void backEdgeFromKernelToBuiltInsIsForbiddenAndFormsACycle() {
        Map<String, Set<String>> back = graph(
                BUILTIN_PACKAGE + ">" + KERNEL_PACKAGE,
                KERNEL_PACKAGE + ">" + BUILTIN_PACKAGE);

        assertEquals(List.of(KERNEL_PACKAGE + " -> " + BUILTIN_PACKAGE), forbiddenEdges(back));
        assertFalse(findCycle(withoutRoot(back)).isEmpty());
    }

    @Test
    void tokenToAskEdgeIsForbidden() {
        Map<String, Set<String>> back = graph(
                ASK_PACKAGE + ">" + TOKEN_PACKAGE,
                TOKEN_PACKAGE + ">" + ASK_PACKAGE);

        assertEquals(List.of(TOKEN_PACKAGE + " -> " + ASK_PACKAGE), forbiddenEdges(back));
        assertFalse(findCycle(withoutRoot(back)).isEmpty());
    }

    @Test
    void askToRootEdgeIsForbidden() {
        Map<String, Set<String>> edge = graph(ASK_PACKAGE + ">" + ROOT_PACKAGE);

        assertEquals(List.of(ASK_PACKAGE + " -> " + ROOT_PACKAGE), forbiddenEdges(edge));
    }

    @Test
    void twoPackageCycleIsFound() {
        Map<String, Set<String>> twoCycle = graph("a>b", "b>a");

        assertEquals(List.of("a", "b", "a"), findCycle(twoCycle));
    }

    @Test
    void longerCycleBehindAnAcyclicBranchIsFound() {
        Map<String, Set<String>> longer = graph("a>b", "a>c", "c>d", "d>e", "e>c");

        assertEquals(List.of("c", "d", "e", "c"), findCycle(longer));
    }

    @Test
    void exceptionToInputEdgeIsForbidden() {
        Map<String, Set<String>> edge = graph(EXCEPTION_PACKAGE + ">" + INPUT_PACKAGE);

        assertEquals(List.of(EXCEPTION_PACKAGE + " -> " + INPUT_PACKAGE), forbiddenEdges(edge));
    }

    @Test
    void exceptionToInternalTextEdgeIsForbidden() {
        Map<String, Set<String>> edge = graph(EXCEPTION_PACKAGE + ">" + TEXT_PACKAGE);

        assertEquals(List.of(EXCEPTION_PACKAGE + " -> " + TEXT_PACKAGE), forbiddenEdges(edge));
    }

    @Test
    void inputToInternalTokenEdgeIsForbidden() {
        Map<String, Set<String>> edge = graph(INPUT_PACKAGE + ">" + TOKEN_PACKAGE);

        assertEquals(List.of(INPUT_PACKAGE + " -> " + TOKEN_PACKAGE), forbiddenEdges(edge));
    }

    @Test
    void internalToExceptionEdgeIsForbidden() {
        Map<String, Set<String>> edge = graph(INTERNAL_PACKAGE + ">" + EXCEPTION_PACKAGE);

        assertEquals(List.of(INTERNAL_PACKAGE + " -> " + EXCEPTION_PACKAGE), forbiddenEdges(edge));
    }

    @Test
    void rootToBareInternalEdgeIsForbidden() {
        Map<String, Set<String>> edge = graph(ROOT_PACKAGE + ">" + INTERNAL_PACKAGE);

        assertEquals(List.of(ROOT_PACKAGE + " -> " + INTERNAL_PACKAGE), forbiddenEdges(edge));
    }

    @Test
    void internalTextMayUseNoOtherConsolePackage() {
        for (String target : KNOWN_PACKAGES) {
            if (!target.equals(TEXT_PACKAGE)) {
                Map<String, Set<String>> edge = graph(TEXT_PACKAGE + ">" + target);

                assertEquals(List.of(TEXT_PACKAGE + " -> " + target), forbiddenEdges(edge));
            }
        }
    }

    @Test
    void unknownSubPackageIsReported() {
        Map<String, Set<String>> typo =
                graph(EXCEPTION_PACKAGE + ">" + ROOT_PACKAGE + ".excption");

        assertEquals(List.of(ROOT_PACKAGE + ".excption"), unknownPackages(typo));
    }

    @Test
    void staticImportCountsAsAnEdgeToThePackageOfItsType() {
        String source = "package " + INTERNAL_PACKAGE + ";\n"
                + "import static " + EXCEPTION_PACKAGE + ".SomeType.EMPTY;\n";

        Map<String, Set<String>> graph =
                graphOf(INTERNAL_PACKAGE, importsOf(source), new TreeMap<>());

        assertEquals(Set.of(EXCEPTION_PACKAGE), graph.get(INTERNAL_PACKAGE));
    }

    @Test
    void staticStarImportCountsAsAnEdgeToThePackageOfItsType() {
        String source = "import static " + EXCEPTION_PACKAGE + ".SomeType.*;\n";

        assertEquals(EXCEPTION_PACKAGE, packageOf(importsOf(source).get(0)));
    }

    @Test
    void starImportCountsAsAnEdgeToThatPackage() {
        String source = "package " + INTERNAL_PACKAGE + ";\nimport " + EXCEPTION_PACKAGE + ".*;\n";

        Map<String, Set<String>> graph =
                graphOf(INTERNAL_PACKAGE, importsOf(source), new TreeMap<>());

        assertEquals(Set.of(EXCEPTION_PACKAGE), graph.get(INTERNAL_PACKAGE));
    }

    @Test
    void nestedTypeImportMapsToThePackageOfItsOuterType() {
        assertEquals(EXCEPTION_PACKAGE, packageOf(EXCEPTION_PACKAGE + ".SomeType.Node"));
    }

    @Test
    void importInsideABlockCommentIsNotAnEdge() {
        String source = "/*\nimport " + EXCEPTION_PACKAGE + ".SomeType;\n*/\n"
                + "import " + TEXT_PACKAGE + ".Names;\n";

        assertEquals(List.of(TEXT_PACKAGE + ".Names"), importsOf(source));
    }

    @Test
    void importAndLinkInsideAJavadocAreNotEdges() {
        String source = "/**\n * Uses {@link " + EXCEPTION_PACKAGE + ".SomeType}.\n"
                + " * import " + EXCEPTION_PACKAGE + ".SomeType;\n */\n"
                + "package " + ROOT_PACKAGE + ";\n";

        assertEquals(List.of(), importsOf(source));
    }

    @Test
    void importInsideALineCommentIsNotAnEdge() {
        String source = "// import " + EXCEPTION_PACKAGE + ".SomeType;\n";

        assertEquals(List.of(), importsOf(source));
    }

    @Test
    void crlfLineEndingsDoNotHideOrMergeImports() {
        String source = "package " + INTERNAL_PACKAGE + ";\r\n\r\n"
                + "import " + EXCEPTION_PACKAGE + ".SomeType;\r\n"
                + "// import " + TEXT_PACKAGE + ".Names;\r\n"
                + "import " + ROOT_PACKAGE + ".DiwanConsoleException;\r\n";

        assertEquals(List.of(EXCEPTION_PACKAGE + ".SomeType",
                ROOT_PACKAGE + ".DiwanConsoleException"), importsOf(source));
    }

    @Test
    void importsOutsideTheConsoleModuleAreNotEdges() {
        String source = "import java.util.List;\nimport org.aristonis.diwan.contracts.Foo;\n"
                + "import org.aristonis.diwan.consoles.Bar;\n";

        Map<String, Set<String>> graph =
                graphOf(ROOT_PACKAGE, importsOf(source), new TreeMap<>());

        assertEquals(Set.of(), graph.get(ROOT_PACKAGE));
    }

    @Test
    void importAfterAStringHoldingACommentOpenerIsStillCounted() {
        String source = "class A { String s = \"/*\"; }\n"
                + "import " + EXCEPTION_PACKAGE + ".SomeType;\n/* real */\n";

        assertEquals(List.of(EXCEPTION_PACKAGE + ".SomeType"), importsOf(source));
    }

    @Test
    void importAfterATextBlockHoldingACommentOpenerIsStillCounted() {
        String source = "class A { String s = \"\"\"\n  /* \\\" \"\"\"; }\n"
                + "import " + EXCEPTION_PACKAGE + ".SomeType;\n";

        assertEquals(List.of(EXCEPTION_PACKAGE + ".SomeType"), importsOf(source));
    }

    @Test
    void charLiteralSlashNextToStarDoesNotOpenAComment() {
        String source = "class A { char a = '/'; char b = '*'; }\n"
                + "import " + EXCEPTION_PACKAGE + ".SomeType;\n";

        assertEquals(List.of(EXCEPTION_PACKAGE + ".SomeType"), importsOf(source));
    }

    @Test
    void rootStarImportCountsAsAnEdgeToTheRoot() {
        String source = "package " + EXCEPTION_PACKAGE + ";\nimport " + ROOT_PACKAGE + ".*;\n";

        Map<String, Set<String>> graph =
                graphOf(EXCEPTION_PACKAGE, importsOf(source), new TreeMap<>());

        assertEquals(Set.of(ROOT_PACKAGE), graph.get(EXCEPTION_PACKAGE));
    }
}
