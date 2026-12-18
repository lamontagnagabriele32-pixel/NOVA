# Developing NOVA

[Current engineering report](docs/FINAL_ENGINEERING_REPORT.md) · [Component map](docs/PROJECT_FILE_MAP.md) · [Standalone MDK](docs/developers/MDK.md) · [Rust Studio](nova-studio-rust/README.md)

Use JDK 17. Stage the terminal tools using the [installation guide](INSTALLATION.md), then run `nova test --loader` from a source installation to run the Gradle suites. This is distinct from `nova test`, which works on a local mod project.

## Underlying developer tasks

~~~powershell
.\gradlew.bat clean build --console=plain
.\gradlew.bat -PwithDevTools :nova-devtools:stageCli check :nova-runtime:runDevToolsTests --console=plain
pwsh -NoProfile -File scripts/test.ps1
~~~

Use `bash gradlew` for the underlying Gradle commands on POSIX. `scripts/test.ps1` also exercises the existing Windows JDK-only build. The historical independent Bash build script remains a legacy workflow. Optional IntelliJ tooling uses `-PwithPlugin`. The Rust Studio workspace has its own Cargo lockfile and can be checked from `nova-studio-rust/` with `cargo test --locked --workspace`.

## Documentation workflow

~~~text
node website/reference.mjs --refresh
node website/reference.mjs --check
npm --prefix website run build
npm --prefix website test
~~~

Refresh the snapshot whenever a command definition changes. Run `python scripts/check-public-docs.py` for repository links. The [test report](NOVA_TEST_REPORT.md) gives current coverage.
