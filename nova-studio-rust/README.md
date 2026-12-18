# NOVA Studio for mod developers

Studio is an optional Rust/eframe application. It runs the Java CLI dispatcher with argument arrays and a project working directory. It does not need the legacy JavaFX IDE or a separate Rust implementation of the compiler.

## Build from the repository root

Install Rust with Cargo, native linker tools and a JDK 17. On Windows use the MSVC Rust toolchain with the Visual C++ build tools. Use an extracted MDK or stage the CLI in the same checkout.

~~~sh
cargo build --locked --manifest-path nova-studio-rust/Cargo.toml -p nova-studio
cargo test --locked --manifest-path nova-studio-rust/Cargo.toml --workspace
~~~

The debug binary is under `nova-studio-rust/target/debug/`. On Windows it is `nova-studio.exe`. Select a trusted absolute MDK path in the first field or set `NOVA_HOME` to the directory containing `mdk.json`. Studio also discovers a staged source checkout above its executable. The environment overrides saved preferences. Use `JAVA_HOME` or `NOVA_JAVA` for JDK selection.

## Workspace

1. Set **Project or parent** to an existing absolute parent directory. Choose a name and a template. **Create** calls the CLI and opens the generated main source. For existing work enter the project root and use **Open / Refresh**.
2. Select a text file in Explorer. Files larger than 4 MB are refused. Save with Ctrl+S or **Save**. External changes block save. Copy unsaved edits before discarding them and refreshing. Select **Diagnostics** on a Nova source to check the editor buffer through the Java language server.
3. Enter one trusted dependency directory per line. **validate**, **build**, **test** and **runClient** save changes first and pass these paths through repeated `--mod` options. **History** shows completed jobs. Console output is collected on exit. The terminal runs selected Nova commands only and splits tokens on whitespace. Use the dependency fields or an external terminal for paths with spaces.
4. **Debug** launches a three-tick DevHost under JDI. Studio requests the first generated dispatch stack over stdio DAP, resumes and reports termination. This needs a standalone project with a handler, such as hello-world. JVM line numbers refer to generated Java. Arbitrary breakpoints, source stepping, game attach and interactive variable editing are unavailable.
5. **runClient** delegates to the launcher. Offline mode is selected initially. The cache and a licensed Minecraft 1.20.1 installation are required. Close Minecraft normally before closing Studio. Avoid untrusted projects, which can run code with your account permissions.

**Docs** opens the local CLI reference. Theme and MDK preferences use eframe storage. The optional `--legacy-ui` switch exposes an older experimental interface with incomplete controls. Its separate compiler, TCP clients and designers are outside the supported workspace workflow. The legacy DAP echo listener has been replaced with a stdio bridge.

## Integration harness

`python scripts/verify-studio.py` is an explicit interactive desktop and game test. It opens a native window, drives workspace handlers in a temporary directory, validates the edited archive and requires a mod load log, edited greeting, graphics backend and requested stop. Run only with desktop and game launch permission. CI does not run this test.
