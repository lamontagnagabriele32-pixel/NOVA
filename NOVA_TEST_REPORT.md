# NOVA test report — 2026-11-28

[Current engineering report](docs/FINAL_ENGINEERING_REPORT.md) · [Component map](docs/PROJECT_FILE_MAP.md) · [Standalone MDK](docs/developers/MDK.md) · [Rust Studio](nova-studio-rust/README.md)

The dated evidence below covers an earlier revision.

## Environment

Windows 11 x64, JDK 17.0.12, Gradle 8.5, PowerShell 7.6.9, CMD, Git Bash and Node 24.18.0. Real client checks used an existing Minecraft: Java Edition 1.20.1 cache, an offline development user and an isolated game directory.

## Results

| Command or check | Result and scope |
| --- | --- |
| `gradlew.bat clean -PwithDevTools :nova-devtools:stageCli --console=plain` | Passed. The CLI and dependency JARs were staged by a clean Windows Gradle build. |
| `nova test --loader` | Passed. Compiler 58, runtime 15, launcher 25, integration 17, launch plumbing 12, official CLI 9 and runtime-devtools 8. Total 144 reported passes, 0 failures. Environment-dependent assertions in existing suites can self-skip. |
| `pwsh -NoProfile -ExecutionPolicy Bypass -File scripts/test.ps1` | Passed separately from Gradle. The six suites reported 136 passes, 0 failures. |
| `nova create ExampleMod`, followed by `version`, `validate`, `build --release`, `test` | Passed from a new project directory outside the checkout with the CLI on PATH. Candidate ZIP was emitted. Project test reported 2 passed and 1 skipped because the new template had no optional compiler fixtures. |
| `nova install --offline` and `nova runClient --offline --game-dir <temp> --stop-on "Backend library" --max-seconds 90` | Passed. The installer found the existing cache. The real bootstrap printed `mod examplemod: LOADED` and `Hello from ExampleMod!`. Minecraft reached LWJGL and the launcher reported the requested stop. |
| `scripts\nova.cmd version`, PowerShell launcher help and Git Bash launcher version | Passed on Windows. The real client workflow also used `nova` from PATH. |
| `nova runServer`, `nova update` | Supported-error paths verified. Both returned 4, with no server start or update operation. |
| `node website/reference.mjs --check` | Passed against the current staged CLI. |
| `npm --prefix website run build` and `npm --prefix website test` | Passed. The build emitted 26 pages. Tests cover routes, anchors, search and CLI examples. |
| `scripts/verify-examples.ps1`, item and block source checks, and `python scripts/launch-artifacts.py` | Passed. Built the three public examples using their dependency graph, checked the two portal code examples and validated the seven distribution-development JARs. |
| `cargo test --locked --workspace` | Passed, seven Rust tests. |
| `python scripts/check_wiki.py` | Legacy check failed. It checked 123 Nova blocks and flagged 119 historical snippets. The new public link and portal checks passed. |
| Browser interaction | Passed. Opened Documentation from Home, searched for `runClient offline`, followed the command anchor, copied the example, followed next-page navigation and opened Installation through the mobile menu. |
| Linux Ubuntu under WSL | Passed with an isolated Gradle cache on Ubuntu x64 and OpenJDK 17.0.21.1. Staging, Bash launcher version and validate, and the full Gradle suite passed. The Linux suite reported the same 144 passes and exercised linked-build rejection. The pre-existing WSL Gradle cache was corrupt. No Linux game launch was attempted. |

Before correction, the new CLI suite caught unknown commands reporting a missing argument. The case passed on rerun. The example verifier also needed the explicit core dependency that builds now validate. Browser testing found the Windows Python static server served JavaScript modules as `text/plain`. The repository preview command now serves the correct MIME type, and search, navigation and copy-code passed on retest.

Full Windows command evidence is in `%TEMP%/nova-eng-final-tests.log`. The real Minecraft trace is in `%TEMP%/nova-eng-client-final.log`. Linux evidence is in `%TEMP%/nova-eng-linux-full.log`. The startup smoke test stops at the render milestone. Gameplay, graceful shutdown, live authentication, dedicated servers, a clean-machine player install and automated updates are outside its scope. Interactive IntelliJ, Studio and LSP work was not exercised on this pass.

See the [architecture audit](NOVA_ARCHITECTURE_REPORT.md), [performance measurements](NOVA_PERFORMANCE_REPORT.md) and [documentation status](NOVA_DOCUMENTATION_STATUS.md).
