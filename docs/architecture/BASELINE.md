# Technical baseline

The [verification record](../../NOVA_PUBLIC_READINESS.md) reports evidence for this working tree. Earlier local records include the October Windows harnesses, November Minecraft startup verdict, prior Java reports and Rust migration documents. October acceptance attempts encountered environment and launch issues. Historical claims about all registries, full hot reload, audit clearance and bundled installers require their own evidence.

| Capability | Classification | Working-tree evidence and boundary |
| --- | --- | --- |
| Mod identity and discovery | Verified | CLI and bootstrap consume explicit paths. Directory discovery in a general Minecraft mods folder is missing. |
| Manifest and dependency resolver | Verified | CLI, fixtures and runtime suites cover accepted metadata, errors, deterministic order and dependency failures. |
| Bootstrap and lifecycle | Verified | Startup and handoff reached real 1.20.1 client. Simulated teardown verifies reverse ordering and process handling. Windows real-game stop uses force. |
| Compiler and runtime | Verified for exercised syntax | Lexer, parser, checker, Java generation and execution tested. Compile output is a project-local class directory. |
| Local live reload | Verified in tested tooling | Protocol/runtime tests exercise local authentication and safe-point outcomes. Registry changes can require restart. No general in-game reload claim. |
| Events, registries, resources | Partially verified | Java event bus, compiled handlers, adapter hooks and resource lookups exist. Broad real-world behavior remains unverified. |
| Version selection | Verified for target | Launcher parses version JSON, resolves Java and supports explicit local files. JSON parsing or alternate versions entering the catalog does not establish compatibility. |
| Installation and integrity | Implemented, verification scoped | Tests cover official-style download integrity and local installation requirements. Minecraft provisioning uses an existing cache in current acceptance. |
| Configuration | Partial | Launch flags and editor settings exist. A public general-purpose mod config API is missing. |
| Diagnostics and logging | Implemented and verified in scope | Compiler diagnostics, loader statuses and game output exist. Dedicated crash-report publishing is missing. |
| Pack and standalone mod file import | Missing from public launch workflow | Runtime has resource JAR and reflective module primitives. Standard game CLI expects source directories and generated classes. |
| Studio, LSP and IntelliJ | Partially implemented | Rust workspace and JavaFX tooling exist, with editor/language server code and a gated IntelliJ module. Interactive editor and debugger readiness require separate checks. |
| Release installer and updater | Incompletely verified | Historical Windows bundles and packaging scripts exist. Their provenance and clean-machine install remain open. |
| Catalog and platform profiles | Planned | Local schema and drafts exist. External approval is pending. |

## Trust boundaries

Review the [security policy](../../SECURITY.md). Nova executes mod JVM code with the user's account, and its resource and class loading assume trusted project trees. Review resource-path containment before introducing untrusted packages. The launcher validates allowed hosts and published checksums for managed Minecraft downloads. Explicit local files and cache content remain user trust decisions.

Separate prototype marketplace and CurseForge API code from the tested loader path. Credentials, platform permissions, provenance verification and install flows require their own review before public use. Raw local logs and session files are unsuitable for publishing. See the [dependency inventory](DEPENDENCIES.md).
