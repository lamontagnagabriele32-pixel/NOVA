# Install the NOVA CLI

For an independent terminal toolchain, follow the [MDK installation guide](docs/developers/MDK.md). The following instructions use a source checkout.

Use a complete NOVA source checkout, JDK 17 and network access to Maven Central for the initial Gradle build. Running Minecraft requires a Minecraft: Java Edition license, acceptance of its EULA and a desktop with a supported graphics driver.

## Windows

From the repository root in PowerShell:

~~~powershell
.\gradlew.bat -PwithDevTools :nova-devtools:stageCli
$env:PATH = "$(Join-Path $PWD scripts);$env:PATH"
nova help
nova doctor
~~~

In CMD from the repository root:

~~~bat
gradlew.bat -PwithDevTools :nova-devtools:stageCli
set "PATH=%CD%\scripts;%PATH%"
nova version
~~~

For future sessions, add the checkout's absolute `scripts` directory to your user Path in Windows Environment Variables. PowerShell and CMD use `scripts/nova.cmd`. You can also invoke `pwsh -NoProfile -File <checkout>/scripts/nova.ps1`.

## Linux and macOS

From the repository root:

~~~sh
bash gradlew -PwithDevTools :nova-devtools:stageCli
chmod +x scripts/nova
export PATH="$PWD/scripts:$PATH"
nova help
~~~

Put the absolute scripts directory in your shell startup PATH to keep it across sessions. The Gradle configuration includes platform-specific JavaFX dependencies. See the [current test report](NOVA_TEST_REPORT.md) for platform coverage.

## Environment and game installation

| Setting | Purpose |
| --- | --- |
| `JAVA_HOME` | JDK used by Gradle and by the wrappers when `NOVA_JAVA` is absent. |
| `NOVA_JAVA` | Full executable path for the CLI JVM. Use a JDK when compiling mods. |
| `NOVA_HOME` | Source checkout containing staged `build/cli/lib` if a wrapper is copied elsewhere. |
| `--java FILE` | Explicit Java 17 executable for game installation or launch. |
| `--root DIR` | Isolated Minecraft source-test cache. Defaults to `~/.nova/minecraft`. |

~~~text
nova install
nova create ExampleMod
cd ExampleMod
nova build
nova test
nova runClient
~~~

`nova install` prepares the game files for Nova's development launcher. It uses existing matching cached files and verifies published checksums on the managed online download path. Use `nova install --offline` to check an existing cache without downloading. The standard Minecraft Launcher profile is outside this workflow. The old Nova Studio installer has a separate release qualification process.

See the [CLI reference](NOVA_CLI_REFERENCE.md) and [troubleshooting](TROUBLESHOOTING.md).
