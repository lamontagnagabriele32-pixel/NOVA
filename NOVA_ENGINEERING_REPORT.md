# NOVA engineering report — 2026-11-28

[Current engineering report](docs/FINAL_ENGINEERING_REPORT.md) · [Component map](docs/PROJECT_FILE_MAP.md) · [Standalone MDK](docs/developers/MDK.md) · [Rust Studio](nova-studio-rust/README.md)

The dated evidence below covers an earlier revision.

NOVA now has an official terminal workflow for creating, building, testing, packaging and launching a mod from its own directory. The implementation keeps `nova.mod.json` and the existing compiler, loader and launcher. Gradle stages the CLI and its runtime dependencies.

## Changes

- Added typed command definitions, project-aware dispatch, diagnostics, exit codes, Windows CMD and PowerShell entry points and a Bash launcher.
- Added template creation, local dependency preflight, checked build output replacement, a reproducible source ZIP, a release-candidate check and project-level loader smoke tests. Existing explicit project arguments and advanced commands remain usable.
- Fixed precompiled programs lingering after unload and blocked reload from replacing a program removed during a patch. Resource packs now close on replacement or unregister, validate file containment and protect cached bytes from caller mutation.
- Changed dependency rejection propagation to visit incoming edges once per rejected ID. Launcher log mirroring no longer retains the complete log in memory on the CLI path. Downloader cache hits check size when provided and download streams are closed on failure.
- Added a 10-category static documentation portal plus its landing page, responsive navigation, search, copy-code and a command reference generated from the live CLI.

## Using the result

Follow [installation and PATH setup](INSTALLATION.md), then run:

~~~text
nova create ExampleMod
cd ExampleMod
nova build
nova test
nova runClient
~~~

All commands and their exit codes are in the [generated CLI reference](NOVA_CLI_REFERENCE.md). `runServer` and `update` report unavailable capabilities with exit 4. `install` prepares the Minecraft development cache for the source-staged loader. It does not register a profile with the standard Minecraft Launcher.

The [architecture audit](NOVA_ARCHITECTURE_REPORT.md) records subsystem boundaries. See [tests](NOVA_TEST_REPORT.md), [performance](NOVA_PERFORMANCE_REPORT.md), [documentation status](NOVA_DOCUMENTATION_STATUS.md) and [public readiness](NOVA_PUBLIC_READINESS.md).
