// UNVERIFIED
dependencies {
    testImplementation(project(":testkit"))
    testImplementation(project(":nova-launcher"))
    if (project.rootProject.gradle.startParameter.projectProperties.containsKey("withDevTools")) {
        testImplementation(project(":nova-devtools"))
    }
}
tasks.register<JavaExec>("runTests") {
    classpath = sourceSets["test"].runtimeClasspath
    mainClass.set("dev.nova.integration.IntegrationTests")
    args(rootProject.projectDir.absolutePath)
}
tasks.named("check") { dependsOn("runTests", "runLaunchPlumbingTests", "runCliTests") }
tasks.register<JavaExec>("runLaunchPlumbingTests") {
    classpath = sourceSets["test"].runtimeClasspath
    mainClass.set("dev.nova.integration.LaunchPlumbingTests")
    args(rootProject.projectDir.absolutePath)
}

tasks.register<JavaExec>("runCliTests") {
    classpath = sourceSets["test"].runtimeClasspath
    mainClass.set("dev.nova.integration.NovaCliTests")
    args(rootProject.projectDir.absolutePath)
}
