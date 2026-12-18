# Nova manifest and distribution metadata

The loader reads `nova.mod.json` at the project root. The existing parser rejects unknown top-level keys. Use the [advanced manifest](../../examples/advanced-example/nova.mod.json) as the dependency example.

| Key | Current parser and launcher behavior |
| --- | --- |
| `id` | Required lowercase identifier matching `[a-z][a-z0-9_]{1,63}`. Keep it unique and match the source declaration. |
| `version` | Required numeric major.minor.patch. Keep it aligned with the source. |
| `novaVersion` | Required loader range. Use `0.1.0` for these examples. |
| `main` | Nova source path relative to the project. Required by the source project workflow. |
| `entrypoint` | Parser supports this JVM class name as an alternative, and the runtime provides a reflective factory. The regular CLI source workflow requires `main` and the game path consumes compiled Nova programs. |
| `dependencies` | Optional array of objects with required string `id` and optional `version`, which defaults to `*`. All listed dependencies are required by the resolver. |

Ranges support `*`, exact versions, `>=`, and caret. Caret locks the major above zero and the minor for zero-major versions. The CLI `validate` command validates a graph of supplied source projects. It does not install dependencies or establish game compatibility.

Record Minecraft version, client/server test status, artifact type, license, project URL, source revision and SHA-256 outside the manifest. The [catalog format](../../mods/CATALOG_FORMAT.md) documents how to carry these fields. Nova currently has no standalone mod JAR discovery contract, pack installer or platform-specific loader identifier.
