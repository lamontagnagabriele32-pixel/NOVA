# Standalone NOVA MDK

The 0.1.0 development kit targets JDK 17 and the experimental Minecraft 1.20.1 client. No player release is available. The [CLI reference](../../NOVA_CLI_REFERENCE.md) and [Studio instructions](../../nova-studio-rust/README.md) describe the two entry points.

## Produce a local kit

From the repository root, use JDK 17, Node 22+ and Python 3.10+. Replace the first command with `gradlew.bat -PwithDevTools :nova-devtools:stageCli` in CMD.

~~~sh
bash gradlew -PwithDevTools :nova-devtools:stageCli
node website/reference.mjs --check
python scripts/mdk.py
python scripts/test-mdk-install.py
~~~

The packager reads the exact staged Nova JARs, checks adapter agent metadata and produces `build/mdk/nova-mdk-0.1.0.zip` and its SHA-256 sidecar. It fixes entry order, timestamps and POSIX modes. Cross-platform byte equality of JARs is unqualified.

## Install or switch versions

Verify the archive against a trusted digest **before** running its code. A sidecar delivered with an untrusted ZIP cannot authenticate its origin. With the source checkout available, substitute the trusted 64-character hexadecimal digest for HASH.

~~~sh
python scripts/install-mdk.py build/mdk/nova-mdk-0.1.0.zip ./tools/nova-0.1.0 --sha256 HASH
~~~

Alternatively, extract the verified archive into an unused directory. Add the absolute path to its bin directory to PATH. In PowerShell use `$env:PATH = "$(Resolve-Path tools/nova-0.1.0/bin);$env:PATH"`. In Bash use `export PATH="$PWD/tools/nova-0.1.0/bin:$PATH"`. In CMD use `set "PATH=%CD%\tools\nova-0.1.0\bin;%PATH%"`. Update an old NOVA_HOME override or remove it. Run `nova doctor --verify-mdk` for file integrity. Keep user projects and game caches elsewhere. To update or roll back, change PATH and NOVA_HOME to an independently verified installation.

- `mdk.json` lists schema, tool version, Minecraft target, Java major, sizes and digests.
- `lib/` holds the seven Nova modules, ASM and Gson. `bin/` contains Bash, CMD and PowerShell launchers. Examples, CLI reference and licensing files ship in the ZIP.
- `nova create ExampleMod` creates a manifest, source, README and ignore rules. Inside the project run `nova validate`, `nova build` and `nova test`. The output under `build/nova/artifacts` is a source ZIP. Review it before sharing.
- The MDK contains no game, player profile, Java runtime, Rust binary or Forge. Online provisioning, game launch and the host debugger are separate actions.

## Dependency imports

`nova fetch core.zip --sha256 HASH --offline` verifies a local source package against a trusted pin. When online, an explicit raw.githubusercontent.com HTTPS URL is accepted without redirects. No project manifest can trigger an automatic download. The importer limits compressed and expanded bytes to 32 MiB each and entries to 2048. It accepts a restricted set of portable filenames, checks the root manifest and checks the Nova source. Keep third-party data outside the repository.

The cache stores the verified ZIP under `.nova/dependencies/`. Each import extracts a new review directory. Review it before using the printed `--mod` argument. Pass all required transitive projects to the resolver. It validates ranges and order. The cache never selects a version, authenticates an author or loads an imported mod automatically. A cached hash mismatch fails closed. Inspect the reported file and restore it from a trusted copy.

## Local configuration

Directory-based Java modules can call `ctx.configuration()` from their lifecycle methods. An optional UTF-8 `config.json` at the mod root must be a JSON object no larger than 1 MiB. A missing file yields an empty map. A malformed or linked file raises IOException. The method reads a fresh snapshot on each call. This local file is deliberately excluded from the source ZIP. Nova scripts have no corresponding stable configuration binding.
