plugins {
    id("diwan.java-library")
}

description = "Diwan Console: the Java port of Laravel's illuminate/console, the command library of the Diwan family."

dependencies {
    // An api dependency, because the contracts types (DiwanException and the console contracts)
    // appear in the public signatures.
    api("org.aristonis:diwan-contracts:${property("diwanContractsVersion")}")
    testImplementation("org.aristonis:diwan-contracts-testing:${property("diwanContractsVersion")}")
}

// Reports only: it never fails the build and is not wired into check. The action keeps its values
// local, so the configuration cache can store the task.
tasks.register("codeSize") {
    group = "verification"
    description = "Lists main Java files over 500 code lines."
    val projectDirectory = layout.projectDirectory.asFile
    doLast {
        val limit = 500
        val blockComment = Regex("/\\*.*?\\*/", RegexOption.DOT_MATCHES_ALL)
        val oversized = File(projectDirectory, "src/main/java")
            .walkTopDown()
            .filter { it.isFile && it.extension == "java" }
            .map { file ->
                val codeLines = file.readText().replace(blockComment, "").lines().count { line ->
                    val trimmed = line.trim()
                    trimmed.isNotEmpty() && !trimmed.startsWith("//")
                }
                Pair(codeLines, file.relativeTo(projectDirectory).invariantSeparatorsPath)
            }
            .filter { (count, _) -> count > limit }
            .sortedWith(compareByDescending<Pair<Int, String>> { it.first }.thenBy { it.second })
            .toList()
        if (oversized.isEmpty()) {
            println("No main file over $limit code lines")
        }
        oversized.forEach { (count, path) -> println("$count $path") }
    }
}

// Every Test task, including testOn17, testOn21 and testOn25, reads the main sources from this path.
tasks.withType<Test>().configureEach {
    systemProperty("diwan.console.mainSources", file("src/main/java").absolutePath)
}

// About-header check: every Java file, main, test and the checker itself, must carry its about
// header (rule A18 of docs/documentation-standard.md). The checker writes the marker only on
// success, so a clean tree is up to date on the next run.
val aboutJava = System.getProperty("java.home") + "/bin/java"
val aboutRoot = layout.projectDirectory.asFile
val aboutDirs = listOf("src/main/java", "src/test/java", "scripts")
val aboutMarker = layout.buildDirectory.file("about-headers/ok").get().asFile
val aboutSelfTestMarker = layout.buildDirectory.file("about-headers/self-test-ok").get().asFile

tasks.register<Exec>("aboutHeaders") {
    group = "verification"
    description = "Checks the about header of every Java file."
    workingDir = aboutRoot
    aboutDirs.forEach { dir -> inputs.files(fileTree(File(aboutRoot, dir)) { include("**/*.java") }) }
    outputs.file(aboutMarker)
    commandLine(listOf(aboutJava, "scripts/AboutHeaders.java", "--stamp", aboutMarker.absolutePath) +
        aboutDirs.filter { File(aboutRoot, it).isDirectory })
}

tasks.register<Exec>("aboutHeadersSelfTest") {
    group = "verification"
    description = "Runs the about-header checker against its fixtures."
    workingDir = aboutRoot
    inputs.file(File(aboutRoot, "scripts/AboutHeaders.java"))
    inputs.dir(File(aboutRoot, "scripts/about-fixtures"))
    outputs.file(aboutSelfTestMarker)
    commandLine(aboutJava, "scripts/AboutHeaders.java", "--stamp", aboutSelfTestMarker.absolutePath,
        "--expect", "scripts/about-fixtures")
}

tasks.check {
    dependsOn("aboutHeaders", "aboutHeadersSelfTest")
}
