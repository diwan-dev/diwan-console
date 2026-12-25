pluginManagement {
    includeBuild("build-logic") {
        name = "console-build-logic"
    }
}

rootProject.name = "diwan-console"

// The contracts library is built from its local source until its release is confirmed; then the
// Maven dependency replaces this include. Both modules are substituted by name, because Gradle does
// not match the contracts root project to its module on its own.
includeBuild("../../ContractProject/code") {
    name = "diwan-contracts"
    dependencySubstitution {
        substitute(module("org.aristonis:diwan-contracts")).using(project(":"))
        substitute(module("org.aristonis:diwan-contracts-testing")).using(project(":testing"))
    }
}
