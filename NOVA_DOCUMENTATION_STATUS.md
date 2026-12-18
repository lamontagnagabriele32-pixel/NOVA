# NOVA documentation status — 2026-11-28

[Current engineering report](docs/FINAL_ENGINEERING_REPORT.md) · [Component map](docs/PROJECT_FILE_MAP.md) · [Standalone MDK](docs/developers/MDK.md) · [Rust Studio](nova-studio-rust/README.md)

The dated evidence below covers an earlier revision.

Run the production build and a local preview from the repository root:

~~~sh
npm --prefix website run build
npm --prefix website test
npm --prefix website run preview
~~~

Open http://127.0.0.1:8000/documentation/ or choose **Documentation** from the website navigation. The site has topic cards, a persistent desktop sidebar, a collapsible mobile table of contents, breadcrumbs, previous/next links, version information and local search. Code blocks have a clipboard action and a selection fallback when clipboard access is unavailable.

| Portal content | Coverage |
| --- | --- |
| Introduction and installation | Loader identity, 1.20.1 target, Gradle staging, terminal launchers, PATH, environment variables and game cache |
| CLI and first mod | Every official command, options, examples and exit codes. The quickstart covers the verified create/build/test/client flow. |
| Mod development and architecture | Source manifest, lifecycle, explicit dependency graph, loader modules, resources and status of game hooks |
| Advanced development and compatibility | Debugging and logs, Gradle suites, JVM profiling approach, Studio and IDE boundaries, OS evidence and offline client scope |
| Distribution and troubleshooting | Source ZIP contract, versioning, platform limitations, project validation and installation/game diagnostics |

The Java command definitions drive terminal help and the generated [Markdown reference](NOVA_CLI_REFERENCE.md). [Reference tooling](website/reference.mjs) refreshes both the JSON and Markdown and can check them against the staged CLI. The item and block examples come from actual repository source and passed `nova check`. The website test verifies route targets, DOM anchors, command names, flags and the local search index. Browser smoke checks cover interaction behavior. The separate legacy wiki still has historical compiler snippets outside the portal's checked examples.
