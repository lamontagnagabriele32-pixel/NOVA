// UNVERIFIED (see settings.gradle.kts)
allprojects {
    group = "dev.nova"
    version = "0.1.0"
    repositories { mavenCentral() }
}
subprojects {
    if (name != "nova-intellij-plugin") {
        apply(plugin = "java-library")
        extensions.configure<JavaPluginExtension> { toolchain.languageVersion.set(JavaLanguageVersion.of(17)) }
    }
}

subprojects {
    tasks.withType<org.gradle.api.tasks.bundling.AbstractArchiveTask>().configureEach {
        isPreserveFileTimestamps = false
        isReproducibleFileOrder = true
    }
}
