# NOVA public readiness

[Current engineering report](docs/FINAL_ENGINEERING_REPORT.md) · [Component map](docs/PROJECT_FILE_MAP.md) · [Standalone MDK](docs/developers/MDK.md) · [Rust Studio](nova-studio-rust/README.md)

The dated evidence below covers an earlier revision.

## Engineering update — 2026-11-28

The source-first package now includes an official [CLI installation](INSTALLATION.md), [generated reference](NOVA_CLI_REFERENCE.md), a [documentation portal](website/README.md) and a staged terminal workflow. A freshly scaffolded mod built, passed its loader smoke test and loaded in the real offline Minecraft 1.20.1 Windows client. The launcher reached rendering and the harness stopped it. The full Gradle suites passed on Windows and WSL Ubuntu. See the [current test report](NOVA_TEST_REPORT.md) for exact coverage.

Dedicated servers, automatic updating, a qualified player installer and platform profile recognition remain open. Platform submissions, website deployment and release publication still require maintainer authorization.

## Previous launch verification — 2026-11-27

The local package supports a **source-first development introduction**. See the [maintainer handoff](PUBLIC_LAUNCH/README.md), [technical baseline](docs/architecture/BASELINE.md) and [release checklist](NOVA_RELEASE_CHECKLIST.md).

## Environment and scope

Windows 11 x64 (10.0.26200), JDK 17.0.12, Gradle 8.5, PowerShell 7.6.9, Node 24.18.0, Python 3.14.6 and rustc 1.100.0. The initial core Gradle run launched under Java 25 with Gradle’s Java 17 compilation toolchain. The worktree contained existing changes. Results apply to the local source snapshot.

| Command | Result and evidence | Limits |
| --- | --- | --- |
| `gradlew.bat clean build --console=plain` | Passed, `BUILD SUCCESSFUL`. | Windows core build. |
| `gradlew.bat clean build -PwithDevTools :nova-runtime:runDevToolsTests --console=plain` | Passed. Compiler 58, runtime 12, launcher 25, integration 17, launch plumbing 12 and extra runtime 8. Zero reported failures. | 132 reported passes. A branch that needs Java 17 to be absent self-skips on this machine. |
| `pwsh -NoProfile -ExecutionPolicy Bypass -File scripts/test.ps1` | Passed. All five configured suites passed, with 120 reported passes. | Uses stub and local fixtures where appropriate. |
| `pwsh -NoProfile -ExecutionPolicy Bypass -File scripts/build.ps1` | Passed in a temporary, isolated copy. Downloaded Gson, ASM and JavaFX into an empty dependency cache and built JARs. | Windows. |
| `pwsh -NoProfile -ExecutionPolicy Bypass -File scripts/verify-examples.ps1` | Passed. Three mod builds, deterministic dependency order, missing dependency and unknown-key rejection. | Build and graph tests, not gameplay. |
| `pwsh -NoProfile -ExecutionPolicy Bypass -File scripts/nova.ps1 launch --mc 1.20.1 --offline --install-only` | Passed, `install complete`. | Existing local Minecraft files. |
| `pwsh -NoProfile -ExecutionPolicy Bypass -File scripts/acceptance-real-minecraft.ps1 -Java <jdk17-java.exe> -MaxSeconds 120 -EvidenceDir <temp-path>` | Passed. Compile, client start, mod load and child exit. `mod mc_hello: LOADED` preceded Minecraft reaching the LWJGL backend. | Cached target, offline player. Windows harness force-stops the client at the backend marker. |
| `nova.ps1 launch --mc 1.20.1 --offline --mod <each example> --stop-on "Backend library" --max-seconds 90` | Passed. Loaded all three new examples and core_lib, verified the two startup log lines and reached the render backend. | Registry insertion and world behavior remain unverified. |
| `cargo test --locked --workspace` from `nova-studio-rust/` | Passed, 7 tests. | Studio GUI and debugging interactions were not exercised. |
| `npm --prefix website run build` and `npm --prefix website test` | Passed, 16 pages and their local routes and metadata. Local browser showed desktop and mobile layouts and navigated from Home to Getting Started. | Hosted URLs need maintainer configuration. |
| `python scripts/check-public-docs.py`, `python scripts/verify-catalog.py`, `python scripts/lint_ps1.py` | Passed. Verified links in 107 launch documents, both catalog indexes and 10 PowerShell scripts. | Public links, catalog structure and script syntax patterns. |
| `python scripts/launch-artifacts.py` | Passed. Opened seven development JARs, validated the agent manifest, generated deterministic example ZIP and wrote SHA-256 hashes. | No standalone loader installer. |
| `python scripts/check_wiki.py` | Failed. The final run scanned 172 Markdown files and checked 123 Nova code blocks. It reported 119 legacy blocks that the current compiler rejects. No broken local links or anchors were reported. | Launch documentation has a separate check. |
| `gradlew.bat -PwithDevTools -PwithPlugin :nova-intellij-plugin:buildPlugin` | Incomplete. IDEA dependency extraction filled the disk. | Plugin packaging and UI remain unverified. |
| Studio Windows installer inspection | Scope reviewed statically. The existing executable is unsigned, and its NSIS script requests admin and contains a placeholder website. | No install or uninstall was executed. |
| `wsl -d Ubuntu -- … bash gradlew clean build --console=plain` | Blocked. WSL reported a read-only Gradle cache filesystem, then failed to start. | Linux runner behavior remains unverified. |
| GitHub Actions | All five YAML files parsed with PyYAML 6.0.3 and local equivalents were exercised where feasible. | Hosted workflows not triggered. |

The initial Windows failures exposed dependency URL, source encoding, agent manifest and fallback classpath defects. These were repaired and the principal Windows tests were rerun. Local traces use the `nova-launch-` prefix under `%TEMP%`. Raw Minecraft evidence is in `%TEMP%/nova-public-acceptance/`. Share redacted evidence only.

The example source ZIP SHA-256 is `e17886c1fb2e0dc0ed1219ea178ef82ab3acd651107f769a353d151a7b0bb886`. The [checksum manifest](PUBLIC_LAUNCH/RELEASE_PREPARATION/README.md) describes where to find the local file.

The [known issues](NOVA_KNOWN_ISSUES.md), [compatibility matrix](NOVA_COMPATIBILITY_MATRIX.md) and [platform status](NOVA_PLATFORM_INTEGRATION_STATUS.md) describe the remaining gates.
