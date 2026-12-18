rootProject.name = "nova"
include("nova-protocol", "nova-api", "testkit", "nova-compiler", "nova-runtime", "nova-launcher", "nova-adapter")
// nova-devtools needs JavaFX; opt in with -PwithDevTools
if (providers.gradleProperty("withDevTools").isPresent || providers.gradleProperty("withPlugin").isPresent) {
    include("nova-devtools")
    include("integration-tests")
}
// The IntelliJ plugin needs the IntelliJ Platform Gradle Plugin and network access; opt in with -PwithPlugin
if (providers.gradleProperty("withPlugin").isPresent) include("nova-intellij-plugin")
