# Developing a NOVA mod

[Install the CLI](INSTALLATION.md), then try the verified starter workflow:

~~~text
nova create ExampleMod
cd ExampleMod
nova version
nova validate
nova build
nova test
nova runClient
~~~

## Project layout

| Path | Purpose |
| --- | --- |
| `nova.mod.json` | Loader and build manifest with ID, project version, loader range, main and optional local dependencies. |
| `src/main.nova` | Default entry file. The manifest can select a different project-relative file. Keep the source mod ID aligned with the manifest. |
| `resources/assets/<id>/`, `resources/data/<id>/` | Optional resource namespaces. The runtime also recognizes root-level `assets/` and `data/`. |
| `tests/` | Optional `.nova` compiler fixtures. A fixture must be a complete Nova program. The runner checks its syntax and semantics. |
| `build/nova/generated`, `build/nova/classes` | Generated Java and JVM classes. Reserve these paths for Nova output. |
| `build/nova/artifacts` | Source ZIPs with the entry source, manifest and selected files. |
| `README.md`, `.gitignore` | Project instructions and exclusions for local build and session files. |

The hello-world template logs from `game_start` before Minecraft main. The content template compiles an item declaration. Try `nova create GemMod --template content` to see it. Use `--mod <directory>` for each required local project. `nova test` also compiles the selected graph and checks the actual loader startup and teardown outside Minecraft.

The [manifest specification](docs/mod-distribution/METADATA.md) documents ranges and naming. Read [API boundaries](docs/api/README.md) before using game events, registries or resource lookups. New gameplay claims need a real-client test. The current lifecycle test does not simulate a Minecraft world, networking or a dedicated server.

`nova build --release` runs the lifecycle smoke check and writes a named source candidate. Use the [distribution guide](docs/mod-distribution/README.md) before sharing.
