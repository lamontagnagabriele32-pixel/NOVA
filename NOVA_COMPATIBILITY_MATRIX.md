# NOVA compatibility matrix

[Current engineering report](docs/FINAL_ENGINEERING_REPORT.md) · [Component map](docs/PROJECT_FILE_MAP.md) · [Standalone MDK](docs/developers/MDK.md) · [Rust Studio](nova-studio-rust/README.md)

The dated evidence below covers an earlier revision.

| Environment | Result | Evidence boundary |
| --- | --- | --- |
| Windows 11 x64, JDK 17.0.12, Minecraft: Java Edition 1.20.1 | Client startup and mod load verified | Startup handler runs before Minecraft main. Render backend starts. The Windows harness force-stops the client. |
| Windows 11 x64, Java 17, simulated client | Test suites passed | Stub launch, manifest validation, dependency checks, local download integrity and runtime lifecycle. |
| Other Minecraft client versions, dedicated servers, authenticated play and Realms | Unverified | Version metadata support does not establish adapter compatibility. Public evaluation uses an offline player. |
| Other mod loaders and Minecraft Bedrock | Outside verified scope | Separate formats and runtime contracts. |
| Windows Studio installer | Unqualified | Legacy script inspected. Clean-machine install, provenance and uninstall are pending. |
| Modrinth and CurseForge clients and modpacks | Pending evaluation | Nova profile, tags and file intake need platform decisions. |

See the [verification record](NOVA_PUBLIC_READINESS.md).
