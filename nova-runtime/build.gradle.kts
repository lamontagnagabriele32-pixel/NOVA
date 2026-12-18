// UNVERIFIED
dependencies {
    api(project(":nova-api"));
    api(project(":nova-protocol"));
    implementation("com.google.code.gson:gson:2.10.1");
    testImplementation(project(":testkit"));
    testImplementation(project(":nova-compiler"));
    testImplementation(project(":nova-adapter"));
}

// Create a separate source set for tests that require nova-devtools (ReloadClient, etc.)
// These tests are only compiled and run when -PwithDevTools is passed.
if (project.rootProject.gradle.startParameter.projectProperties.containsKey("withDevTools")) {
    val devToolsTest by sourceSets.creating {
        java {
            srcDir("src/devToolsTest/java")
        }
    }
    // Add dependencies to the devToolsTest source set configurations
    dependencies {
        "devToolsTestImplementation"(project(":nova-devtools"))
        "devToolsTestImplementation"(project(":testkit"))
        "devToolsTestImplementation"(project(":nova-adapter"))
    }
    tasks.register<JavaExec>("runDevToolsTests") {
        classpath = sourceSets["devToolsTest"].runtimeClasspath
        mainClass.set("dev.nova.runtime.DevToolsRuntimeTests")
    }
}

tasks.register<JavaExec>("runTests") {
    classpath = sourceSets["test"].runtimeClasspath
    mainClass.set("dev.nova.runtime.RuntimeTests")
}
tasks.named("check") { dependsOn("runTests") }
