# NOVA CLI reference

Generated from the same command definitions as terminal help. Loader 0.1.0 · Minecraft 1.20.1.

Install the CLI with the [installation guide](INSTALLATION.md). Command names are case-insensitive. Options are case-sensitive.

Use `nova help COMMAND` for details.

An exit code of 0 means success unless a command documents otherwise.

## help

Show command help.

`nova help [COMMAND] [options]`

- `--json` — Emit the full machine-readable reference.

~~~text
nova help
nova help build
nova help --json
~~~

**Expected output** — Command overview or detailed usage.

**Errors and exit codes** — 1 for an unknown command.

## version

Show CLI, loader, project, Minecraft and Java versions.

`nova version [PROJECT]`

~~~text
nova version
~~~

**Expected output** — CLI and loader version, Minecraft target, JVM and OS. Project version when available.

**Errors and exit codes** — 1 for an invalid explicit project.

## doctor

Check Java, the CLI installation, Minecraft cache and an optional project.

`nova doctor [PROJECT] [options]`

- `--net` — Probe the official Minecraft download hosts.
- `--verify-mdk` — Check every extracted file against the MDK manifest.
- `--mod DIR` — Include another local mod project. Repeat for dependencies.

~~~text
nova doctor
nova doctor --verify-mdk
~~~

**Expected output** — Java and compiler checks, cache state, project validation and build tools.

**Errors and exit codes** — 1 for a required check failure.

## create

Create a source project in a new directory.

`nova create NAME [options]`

- `--template NAME` — Choose hello-world (default), content, resources or dependency.

~~~text
nova create ExampleMod
nova create GemMod --template content
~~~

**Expected output** — Path to the new project.

**Errors and exit codes** — 1 for an invalid name, template or existing destination.

## validate

Validate source, metadata, dependency graph and packaged resource layout.

`nova validate [PROJECT ...] [options]`

- `--mod DIR` — Include another local mod project. Repeat for dependencies.

~~~text
nova validate
nova validate --mod ../CoreMod
~~~

**Expected output** — OK: load order, or validation diagnostics.

**Errors and exit codes** — 1 for an invalid project, incompatible loader, or unresolved dependency.

## build

Compile a project and write a source distribution ZIP.

`nova build [PROJECT] [options]`

- `--mod DIR` — Include another local mod project. Repeat for dependencies.
- `--clean` — Remove Nova output for the primary project before compilation.
- `--verbose` — Print project and dependency paths.
- `--release` — Run the loader smoke check before writing the source candidate.

~~~text
nova build
nova build --clean --verbose
nova build --release
~~~

**Expected output** — BUILD OK and the artifact location.

**Errors and exit codes** — 1 for validation, compilation, smoke or I/O failure.

## fetch

Verify and stage a pinned Nova source dependency for inspection in the current project.

`nova fetch ZIP_OR_URL [options]`

- `--sha256 HASH` — Required trusted lowercase SHA-256 of the source ZIP.
- `--offline` — Use only local ZIPs and verified cache entries.

~~~text
nova fetch core.zip --sha256 HASH --offline
~~~

**Expected output** — The verified mod version and a fresh --mod directory. HTTPS is restricted to raw.githubusercontent.com.

**Errors and exit codes** — 1 for an invalid archive, missing pin, offline cache miss or download failure.

## test

Compile the selected graph and run a loader lifecycle smoke test.

`nova test [PROJECT] [options]`

- `--mod DIR` — Include another local mod project. Repeat for dependencies.
- `--loader` — Run the Nova repository Gradle suites from a source installation.

~~~text
nova test
nova test --loader
~~~

**Expected output** — PASS, FAIL and SKIP summary for project checks, or the Gradle suite output.

**Errors and exit codes** — 1 for project failures. The repository mode forwards the Gradle exit code.

## clean

Remove Nova-generated output for the primary project.

`nova clean [PROJECT]`

~~~text
nova clean
~~~

**Expected output** — Generated output removed, or no output present.

**Errors and exit codes** — 1 for an invalid project, linked output path or I/O failure.

## runClient

Build and launch the offline Minecraft development client.

`nova runClient [PROJECT] [options]`

- `--mod DIR` — Include another local mod project. Repeat for dependencies.
- `--root DIR` — Use an isolated Minecraft cache (default ~/.nova/minecraft).
- `--java FILE` — Use the specified Java 17 executable for the game.
- `--offline` — Use existing game files without network access.
- `--game-dir DIR` — Use a separate game directory inside or outside the cache.
- `--dry-run` — Prepare the launch and print the JVM command without starting Minecraft.
- `--stop-on REGEX` — Stop after matching game output. Intended for smoke tests.
- `--max-seconds N` — Limit game execution to a positive number of seconds.

~~~text
nova runClient
nova runClient --offline
~~~

**Expected output** — Mod load and game logs, or the prepared JVM command.

**Errors and exit codes** — 1 for project or usage errors, 7 for Java, 8 for installation, 124 for timeout. Game exit otherwise.

## runServer

Report dedicated server availability.

`nova runServer`

~~~text
nova runServer
~~~

**Expected output** — Dedicated server support is unavailable.

**Errors and exit codes** — 4 (unsupported).

## install

Provision or check the local Minecraft development cache for the installed Nova loader.

`nova install [options]`

- `--root DIR` — Use an isolated Minecraft cache (default ~/.nova/minecraft).
- `--java FILE` — Use the specified Java 17 executable for the game.
- `--offline` — Use existing game files without network access.

~~~text
nova install
nova install --offline
~~~

**Expected output** — install complete.

**Errors and exit codes** — 7 for Java, 8 for missing or invalid game files, 1 for usage errors.

## update

Report whether automatic Nova updates are available.

`nova update`

~~~text
nova update
~~~

**Expected output** — No trusted automatic updater is configured. Verify and extract a new MDK manually.

**Errors and exit codes** — 4 (unsupported).

## check

Check one Nova source file without emitting classes.

`nova check FILE`

~~~text
nova check src/main.nova
~~~

**Expected output** — Source diagnostics.

**Errors and exit codes** — 1 for invalid source or an unreadable file.

## reload

Request a behavioral patch in an active development session.

`nova reload PROJECT`

~~~text
nova reload .
~~~

**Expected output** — Patch outcome.

**Errors and exit codes** — 1 for compile or project errors, 2 when restart is required, 3 for an unavailable or rejected patch.

## watch

Watch the main source and request a reload after each change.

`nova watch PROJECT [COUNT]`

~~~text
nova watch . 1
~~~

**Expected output** — Watch and reload outcomes.

**Errors and exit codes** — Returns the final reload status. A positive COUNT ends the watcher after that many changes.

## launch

Prepare, inspect the command for, or start the Minecraft development client.

`nova launch [options]`

- `--root DIR` — Use an isolated Minecraft cache (default ~/.nova/minecraft).
- `--mc ID` — Select Minecraft version metadata. The verified target is 1.20.1.
- `--version-json FILE` — Use explicit Minecraft version metadata.
- `--mod DIR` — Include another local mod project. Repeat for dependencies.
- `--java FILE` — Use the specified Java 17 executable for the game.
- `--game-dir DIR` — Use a separate game directory inside or outside the cache.
- `--offline` — Use existing game files without network access.
- `--dry-run` — Prepare the launch and print the JVM command without starting Minecraft.
- `--stop-on REGEX` — Stop after matching game output. Intended for smoke tests.
- `--max-seconds N` — Limit game execution to a positive number of seconds.
- `--user NAME` — Offline development player name.
- `--client-jar PATH` — Local client override for offline fixtures.
- `--nova-classpath PATHS` — Explicit launch classpath using the OS path separator.
- `--jvm-arg ARG` — Extra child JVM argument.
- `--grace-ms N` — Delay before a requested stop.
- `--no-assets` — Skip asset provisioning.
- `--install-only` — Prepare game files and exit.
- `--allow-any-java` — Override Java selection for plumbing tests.

~~~text
nova launch --offline --mod . --dry-run
~~~

**Expected output** — Install, command or process logs.

**Errors and exit codes** — 1 for usage/build errors, 7 for Java, 8 for installation, 124 for timeout. Game exit otherwise.

## inspect

Inspect Minecraft launcher metadata against expected fields.

`nova inspect [options]`

- `--root DIR` — Use an isolated Minecraft cache (default ~/.nova/minecraft).
- `--mc ID` — Select Minecraft version metadata. The verified target is 1.20.1.
- `--version-json FILE` — Use explicit Minecraft version metadata.

~~~text
nova inspect --mc 1.20.1
~~~

**Expected output** — PASS, FAIL and blocked metadata checks.

**Errors and exit codes** — 1 for incompatible metadata, 8 for unavailable official metadata.

## devHost

Start the simulated development host with local live reload.

`nova devHost [PROJECT] [options]`

- `--mod DIR` — Include another local mod project. Repeat for dependencies.
- `--ticks N` — Stop after N simulated ticks.
- `--tick-ms N` — Delay between simulated ticks in milliseconds.
- `--auto-join` — Simulate a player join at tick three.

~~~text
nova devHost
nova devHost --ticks 3
~~~

**Expected output** — Registry declarations, local session readiness, and host logs.

**Errors and exit codes** — 1 for project or argument errors. 3 if a module cannot load.
