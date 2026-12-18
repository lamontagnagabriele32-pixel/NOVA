val osName = System.getProperty("os.name").lowercase()
val architecture = System.getProperty("os.arch").lowercase()
val arm64 = architecture in listOf("aarch64", "arm64")
val javafxPlatform = when {
    osName.startsWith("windows") && !arm64 -> "win"
    osName.startsWith("linux") -> if (arm64) "linux-aarch64" else "linux"
    osName.startsWith("mac") -> if (arm64) "mac-aarch64" else "mac"
    else -> error("No JavaFX 21.0.4 distribution configured for $osName/$architecture")
}

dependencies {
    api(project(":nova-compiler"))
    api(project(":nova-runtime"))
    api(project(":nova-launcher"))
    api(project(":nova-protocol"))
    implementation("com.google.code.gson:gson:2.10.1")
    for (module in listOf("base", "controls", "fxml", "graphics", "media", "web")) {
        implementation("org.openjfx:javafx-$module:21.0.4:$javafxPlatform") {
            isTransitive = false
        }
    }
}

tasks.withType<JavaCompile> {
    options.encoding = "UTF-8"
}

tasks.register<Sync>("stageCli") {
    description = "Stages Nova CLI and its runtime JARs for the launchers in scripts/"
    group = "distribution"
    into(rootProject.layout.buildDirectory.dir("cli/lib"))
    from(tasks.jar)
    from(configurations.runtimeClasspath)
}
