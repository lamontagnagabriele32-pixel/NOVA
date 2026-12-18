// UNVERIFIED: written without network access; plugin/IDE versions below are best-effort and MUST be checked against
// https://plugins.jetbrains.com/docs/intellij/ before use. Build only with: gradlew -PwithPlugin :nova-intellij-plugin:buildPlugin
plugins {
    id("java")
    id("org.jetbrains.kotlin.jvm") version "2.0.21"
    id("org.jetbrains.intellij.platform") version "2.2.1"
}
repositories {
    mavenCentral()
    intellijPlatform { defaultRepositories() }
}
dependencies {
    intellijPlatform { intellijIdeaCommunity("2024.2"); bundledPlugin("com.intellij.java") }
    implementation(project(":nova-devtools")) // facade: ReloadService, NovaCli, compiler diagnostics. NEVER depend on nova-runtime internals from the plugin.
}
kotlin { jvmToolchain(17) }
intellijPlatform {
    pluginConfiguration { ideaVersion { sinceBuild = "242" } }
}
