# Modrinth technical requirements

The public [version API](https://docs.modrinth.com/api/operations/createversion/) describes a version name and version number, release type, supported game versions and loaders, dependency objects, and files in a multipart request. Dependencies reference platform project/version identifiers with a relationship type. Nova’s manifest uses local identifiers and version ranges. Resolve and verify each local-to-platform mapping before drafting version JSON.

Illustrative mapping, intentionally incomplete until approval:

| Version input | Proposed evidence |
| --- | --- |
| `version_number` | `1.0.0` for the example mod |
| `version_type` | `alpha` for an approved experimental file |
| `game_versions` | `["1.20.1"]` after that exact artifact is tested |
| `loaders` | Approved identifier supplied by Modrinth |
| `dependencies` | Empty for the Hello World example. A consumer would reference the separately approved dependency with its platform ID. |
| File parts | Approved artifact format and hashes, after install validation |
| Environment | Evidence for the environments claimed in the project or version form |

The [MRPACK specification](https://support.modrinth.com/en/articles/8802351-modrinth-modpack-format-mrpack) defines supported dependency identifiers, download URLs, hashes and environment information. Nova has no supported MRPACK loader dependency contract. Ask how a launcher should discover version pairs, resolve metadata, install files with checksums, build launch arguments and independently validate the app and server behavior. Confirm the API version, credentials, scopes and rate limits before any future client integration.
