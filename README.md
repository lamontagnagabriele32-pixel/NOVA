# NOVA

[Current engineering report](docs/FINAL_ENGINEERING_REPORT.md) · [Component map](docs/PROJECT_FILE_MAP.md) · [Standalone MDK](docs/developers/MDK.md) · [Rust Studio](nova-studio-rust/README.md)

**An independent Minecraft mod loader.**

Create. Extend. Explore.

[Italiano](README.it.md) · [Documentation](docs/index.md) · [Compatibility](COMPATIBILITY.md) · [Roadmap](ROADMAP.md)

NOVA is building a modding ecosystem for Minecraft: Java Edition. It combines a manifest-driven dependency resolver, a runtime that initializes mods before Minecraft starts, and a version-specific game adapter. The Nova language, compiler and editor tools support that loader workflow.

**In development.** The target is the offline Minecraft 1.20.1 development client on Java 17. Evaluate from source. See the [verification record](NOVA_PUBLIC_READINESS.md) for current evidence and limits.

## Start here

[Install the CLI](INSTALLATION.md) · [Command reference](NOVA_CLI_REFERENCE.md)

~~~text
nova create ExampleMod
cd ExampleMod
nova build
nova test
nova runClient
~~~

- **Players** can follow the [roadmap](ROADMAP.md) and check [compatibility](COMPATIBILITY.md) before trying a local build.
- **Mod developers** can [build their first example](docs/getting-started/README.md), then read the [modding guide](MODDING_GUIDE.md).
- **Contributors** can read the [architecture](ARCHITECTURE.md), [development workflow](DEVELOPMENT.md) and [contribution guide](CONTRIBUTING.md).
- **Platform reviewers** can read the [Modrinth and CurseForge status](NOVA_PLATFORM_INTEGRATION_STATUS.md). Official support remains unconfirmed.

This checkout includes an [MIT license](LICENSE) for Nova code and documentation. Dependencies and bundled components have [separate licenses](docs/architecture/DEPENDENCIES.md). NOVA is independent of Mojang Studios and Microsoft.
