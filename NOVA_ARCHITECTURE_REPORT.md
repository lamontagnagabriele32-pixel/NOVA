# NOVA architecture report — 2026-11-28

![Launcher and runtime flow](docs/images/loader-flow.svg)

| Subsystem | Current behavior and engineering assessment |
| --- | --- |
| Loader, discovery and bootstrap | The CLI selects explicit local project paths and performs a graph check. The child JVM independently resolves the bootstrap candidates and loads compiled Nova programs before invoking Minecraft main. No standalone mods-folder scan. |
| Minecraft integration | The agent JAR is the version-sensitive adapter. The offline 1.20.1 Windows client reaches the render backend and loads generated mods. Other game versions, gameplay, account and dedicated server flows need separate implementation or tests. |
| Dependencies | The existing resolver retains deterministic order among loadable mods. Rejection propagation now traverses reverse edges instead of rescanning the graph on each pass. Local project paths remain explicit. |
| Lifecycle and modules | ModLoader initializes modules in dependency order and unloads in reverse order. The precompiled module now removes its active host entry during unload. An overlapping patch can no longer replace a changed entry. The reflective JVM factory is separate from the regular source path. |
| Events and registries | ProgramHost and EventBus provide runtime dispatch, while adapter hooks implement game-facing behavior. Compiler tests verify generated declarations. In-game events, blocks, items, recipes and entities each need real-client coverage before being advertised. |
| Resources | The implementation looks up assets/data by namespace for development projects and resource JARs. Replacement closes the older pack, resource paths are contained, listings close streams and returned bytes cannot mutate cache entries. Tests cover directory and JAR behavior. |
| Runtime configuration | Launcher flags, the manifest and optional Studio settings are available. There is no stable app-independent configuration or networking API for released mods. JVM execution uses current-user permissions. |
| Metadata and packaging | The existing manifest remains the source of truth. CLI checks the entry path, identity and dependencies. Builds stage fresh classes and write a deterministic source archive. An archive can be unpacked and rebuilt. It is not a recognized standalone mod or modpack format. |
| Launcher and installer | The launcher selects Java 17, reuses the existing installer, starts the child and surfaces its output. The managed cache checks published sizes and hashes. Offline mode checks existing files. No official-launcher profile is written. |
| Logging and crash diagnosis | The CLI path streams the child output to console and game log without retaining every line in memory. It forwards child exit status or reports timeout. No dedicated crash-report collection or publication service. |
| CLI, developer tools and build | Gradle stages an installable checkout, and Windows and Bash wrappers preserve the caller's working directory. Regular projects reuse the existing compiler. Repository tests run through Gradle. The Studio run action now supplies the public client command. |
| Language, LSP and IntelliJ | Lexer/parser/checker/Java backend are covered by the compiler suite. Studio and language-server code have independent workflows. This pass did not qualify interactive Studio, LSP or IntelliJ features. |
| Infrastructure and distribution | CI can verify CLI-reference freshness, website navigation and local tests. External distribution channels and app support remain subject to platform review. |

[Engineering report](NOVA_ENGINEERING_REPORT.md) · [Test evidence](NOVA_TEST_REPORT.md)
