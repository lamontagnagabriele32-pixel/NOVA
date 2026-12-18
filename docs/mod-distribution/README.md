# Mod distribution

Run `nova build` to write a source ZIP under `build/nova/artifacts`, or add `--release` to check loader initialization and teardown first. Share a source project with `nova.mod.json`, source, licensed assets, a readme and dependency/version information. Review [metadata](METADATA.md). Run the real validator against the complete graph, compile each project and verify the intended game behavior before advertising compatibility.

The documented launcher consumes explicit project directories and compiled program classes under `build/nova/classes`. Standalone mod JAR installation and platform pack import have no verified public workflow. A source pack can describe multiple directories, pins, licenses and commands in plain documentation. Keep game files, caches, local logs and credentials out of distributions.

See [platform status](../../NOVA_PLATFORM_INTEGRATION_STATUS.md) before attempting a listing.
