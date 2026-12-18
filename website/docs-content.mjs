import { readFile } from 'node:fs/promises';
const example = slug => readFile(new URL('../examples/' + slug + '/src/main.nova', import.meta.url), 'utf8');
const [itemExample, blockExample] = await Promise.all([example('03-custom-item'), example('04-custom-block')]);

export const guides = [
  ['overview', 'Introduction', 'How NOVA fits into Minecraft mod development.', [
    ['What is NOVA?', 'NOVA is an independent loader for Minecraft: Java Edition. It selects source projects explicitly, validates their dependency graph, compiles programs and initializes the runtime in the game JVM.'],
    ['Why a separate loader?', 'The project experiments with a manifest-driven ecosystem and a compiler-backed workflow. Its metadata, runtime and mod artifacts belong to NOVA. Existing mods built for other loaders require their original runtime unless separately ported.'],
    ['Project status', 'The development client targets Minecraft 1.20.1 on Java 17. The public workflow uses an offline development profile. Follow the compatibility guide for verification boundaries.'],
  ]],
  ['install', 'Installation', 'Stage the official CLI and prepare the development client.', [
    ['System requirements', 'Use a complete Nova checkout, JDK 17 and access to Maven Central for the initial Gradle build. Minecraft needs a supported GPU, a desktop session and a Minecraft: Java Edition license.'],
    ['Windows', 'From the checkout, stage the CLI with Gradle. Add its scripts directory to your user PATH, then open a new PowerShell or CMD window. Both shells can resolve nova.cmd.', '.\\gradlew.bat -PwithDevTools :nova-devtools:stageCli\nnova help\nnova doctor'],
    ['Linux and macOS', 'The Bash launcher and Gradle staging task use POSIX launch support and configure matching JavaFX dependencies. Add the scripts directory to PATH. See Compatibility for tested environments.', 'bash gradlew -PwithDevTools :nova-devtools:stageCli\nexport PATH="$PWD/scripts:$PATH"\nnova version'],
    ['Environment', 'NOVA_HOME selects the staged checkout if launchers are copied elsewhere. NOVA_JAVA points to a Java executable for the CLI. JAVA_HOME selects the JDK for Gradle and takes effect in the launcher when NOVA_JAVA is absent. Use --java for a different game JVM.'],
    ['Game cache', 'nova install provisions game files under ~/.nova/minecraft. Pass --root for a separate cache or --offline to check an existing one. Installation does not add a profile to the official Minecraft Launcher.', 'nova install\nnova install --offline'],
  ]],
  ['cli', 'CLI reference', 'Commands, options, examples, outputs and exit codes from the CLI definitions.', []],
  ['first-mod', 'Your first mod', 'Create, build, test, run and package a Hello World project.', [
    ['Create the project', 'Install JDK 17 and stage the CLI using Installation. This workflow uses the same startup handler demonstrated by the checked-in Hello World project.', 'nova create ExampleMod\ncd ExampleMod\nnova version'],
    ['Project files', 'nova.mod.json is the build and loader manifest. src/main.nova is the default entry source. README.md explains the workflow and .gitignore excludes generated files. Use resources/assets/<id>/ and resources/data/<id>/ for optional resources, and tests/ for optional compiler fixtures.'],
    ['Write a startup handler', 'The source declares the same project ID as nova.mod.json. game_start executes in the bootstrap before Minecraft’s own main. The message appears in the launcher output.', 'mod "examplemod" {\n    name = "ExampleMod"\n    version = "1.0.0"\n}\n\non game_start() {\n    log("Hello from ExampleMod!")\n}'],
    ['Build, test and run', 'Validation prints the load order. The build emits generated Java, JVM classes and a source ZIP. Test runs compiler checks and the loader smoke test. Use the launcher log for diagnostics.', 'nova validate\nnova build\nnova test\nnova runClient'],
    ['Package for review', 'Share the source ZIP in build/nova/artifacts along with the exact loader version and tested environments. A release candidate runs the lifecycle smoke check before writing the source archive.', 'nova build --release'],
  ]],
  ['mod-development', 'Mod development', 'Understand the mod lifecycle and the scope of the development API.', [
    ['Entry points and lifecycle', 'The CLI compiles one .nova file selected by main. PrecompiledModModule installs the generated NovaProgram in ProgramHost. The bootstrap fires game_start before game main and attempts game_stop during normal shutdown.'],
    ['Events and registrations', 'The Nova language recognizes the startup handler and other game events. The Minecraft adapter contains event and registry hooks. Only behavior exercised by a real game test should be described as compatible. Item declarations are compiled by the content template.'],
    ['Declare an item', 'The compiler checks the item declaration and generates JVM classes. Verify registry insertion and rendering in Minecraft before making a compatibility claim.', itemExample.trim()],
    ['Declare a block', 'This checked-in source example demonstrates the block syntax. Resource loading and behavior in a world require a separate test.', blockExample.trim()],
    ['Resources and data', 'Use assets/<mod-id>/ and data/<mod-id>/ at the project root or nested under resources/. The runtime can look up namespaced assets. Recipes, entities and registry behavior need explicit in-game verification.'],
    ['Configuration and networking', 'Project configuration uses nova.mod.json and launch flags. Directory-based Java modules can call ctx.configuration() to read optional config.json. The script language has no stable configuration or networking API. The local reload protocol is a developer mechanism.'],
    ['Dependencies and inter-mod interaction', 'Declare required local mods by ID and version range. Pass them as repeated --mod DIR options when building, testing or running the primary project. Dependency resolution verifies order and versions. Use nova fetch with a trusted SHA-256 pin to stage a source archive for review before selecting a directory. Automatic transitive downloads are unavailable.', 'nova validate --mod ../CoreMod\nnova test --mod ../CoreMod\nnova runClient --mod ../CoreMod'],
  ]],
  ['architecture', 'Architecture', 'Follow the loader from the terminal to the Minecraft JVM.', [
    ['Compiler and launcher', 'The CLI checks the manifest and dependency graph. The compiler lexes, parses and checks Nova source before emitting Java and JVM classes. The launcher resolves Java, Minecraft metadata and game artifacts, then constructs and supervises a child JVM.'],
    ['Selection and resolution', 'Projects enter through explicit paths. The dependency resolver reports duplicate IDs, incompatible loader ranges, missing dependencies and cycles. It orders the remaining candidates with dependencies first.'],
    ['Bootstrap and runtime', 'GameMain creates ProgramHost, registers the version-specific adapter and loads each precompiled program with ModLoader. An unload disposes the module’s host entry and resource registration. The game main runs after Nova initialization.'],
    ['Integration and resources', 'The Java agent hooks version-sensitive game classes. Runtime packs resolve directory and JAR resources. Directory entries remain under the selected pack namespace. A package or class loader does not isolate a mod from current-user permissions.'],
  ]],
  ['advanced', 'Advanced development', 'Repository tests, debug workflow and tooling boundaries.', [
    ['Repository testing', 'Run nova test --loader from a staged source checkout. It delegates to the repository Gradle wrapper and runs compiler, runtime, launcher, integration and CLI suites. Build the site independently with Node.', 'nova test --loader\nnpm --prefix website run build\nnpm --prefix website test'],
    ['Debugging and logs', 'Use nova doctor and nova validate before launch. The launcher streams the child process log and records logs/nova-launch.log inside the game directory. Redact account information, session files and personal paths from reports.'],
    ['Underlying build and profiling', 'Use the Gradle wrapper for module builds and test tasks. Profile a reproducible workload with the JDK tools, record stdout logging and startup flags, and compare on the same Java and Minecraft builds. No profiling claims are implied by the CLI.'],
    ['Studio, LSP and IntelliJ', 'The repository contains JavaFX tools, a Rust Studio workspace with language-server components and an IntelliJ plugin gated by -PwithPlugin. These have separate verification requirements. The supported CLI workflow does not require an IDE or debugger.'],
    ['Former development commands', 'check FILE.nova checks one source. reload DIRECTORY and watch DIRECTORY use a compatible active reload session. launch and inspect expose advanced launcher features. The simulated DevHost is the verified local reload harness.'],
  ]],
  ['compatibility', 'Compatibility', 'Check Java, Minecraft, operating systems and known limitations.', [
    ['Verified target', 'Use Java 17 and Minecraft: Java Edition 1.20.1. Windows client smoke testing verifies startup, mod loading and arrival at the render backend. It does not exercise gameplay, registries or a dedicated server.'],
    ['Operating systems', 'PowerShell and CMD are the Windows entry points. The Bash launcher and CLI process suite passed on Ubuntu under WSL. macOS staging is configured and remains unverified. The real game startup evidence is for Windows.'],
    ['Client and server', 'The CLI starts an offline development profile. Microsoft authentication, Realms and a dedicated Nova server are unavailable through this workflow. nova runServer reports this limitation with exit code 4.'],
    ['Other loaders and versions', 'No Forge, Fabric, NeoForge or Quilt compatibility is claimed. Other Minecraft versions or Java versions require separate adapter and runtime validation.'],
  ]],
  ['distribution', 'Distribution', 'Package source and state compatibility without overclaiming platform support.', [
    ['Source ZIP', 'nova build writes a project source ZIP under build/nova/artifacts. It contains the manifest, entry source, selected resources, optional .nova test fixtures and optional documentation and license files. It can be unpacked and rebuilt with NOVA.'],
    ['Version and dependencies', 'Use the manifest for project ID, version, loader range, main and required dependencies. Record Minecraft and environment compatibility, source revision and hashes in release notes. Dependencies remain separate local projects.'],
    ['GitHub and platform submissions', 'After maintainer approval, publish an identified source artifact and checksum through the official repository. Modrinth and CurseForge recognition and app profile support require their own approval. A Nova ZIP is not a platform modpack and neither automatic modpack install nor standalone mod JAR discovery is implemented.'],
  ]],
  ['troubleshooting', 'Troubleshooting', 'Interpret common CLI and development-client failures.', [
    ['Java not found or incompatible', 'Run nova doctor. Point JAVA_HOME at JDK 17. NOVA_JAVA selects the launcher JVM, while the --java flag selects the game JVM. Exit 7 indicates the launch Java check failed.'],
    ['Invalid project or missing dependency', 'Check the main path in nova.mod.json and keep it inside the project. Keep the source mod ID and manifest ID aligned. For RES003, pass the required project with --mod and check its version.'],
    ['Compile or package failure', 'Read the first compiler diagnostic and run nova validate. A failed build can leave an older artifact in place. Use nova build --clean when you want to discard earlier Nova output first.'],
    ['Client initialization and runtime crash', 'Check the cached files with nova install --offline and inspect the launcher log. Installation errors use exit 8. Test the same project with nova test to separate loader failures from adapter or Minecraft issues.'],
    ['Registry and server issues', 'Validate the mod first, then reproduce registry issues in an isolated 1.20.1 world. An item compilation result alone is not proof of registration. Dedicated server support is unavailable through nova runServer.'],
  ]],
];
