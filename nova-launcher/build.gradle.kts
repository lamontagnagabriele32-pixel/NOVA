// UNVERIFIED (no Gradle available). Uses only JDK classes (java.net.http); tests use jdk.httpserver.
dependencies { api(project(":nova-runtime")); api(project(":nova-adapter")); testImplementation(project(":testkit")) }
tasks.register<JavaExec>("runTests") {
    classpath = sourceSets["test"].runtimeClasspath
    mainClass.set("dev.nova.launcher.LauncherTests")
    args(rootProject.projectDir.absolutePath)
}
tasks.named("check") { dependsOn("runTests") }
