// UNVERIFIED. Needs a JDK at runtime (javax.tools) - see docs/decisions/ADR-002.
dependencies {
    api(project(":nova-api"))
    testImplementation(project(":testkit"))
    testImplementation(project(":nova-adapter"))
}
tasks.register<JavaExec>("runTests") {
    description = "Runs the dependency-free test main (same one scripts/test.sh runs)"
    classpath = sourceSets["test"].runtimeClasspath
    mainClass.set("dev.nova.compiler.CompilerTests")
    args(rootProject.projectDir.absolutePath)
}
tasks.named("check") { dependsOn("runTests") }
