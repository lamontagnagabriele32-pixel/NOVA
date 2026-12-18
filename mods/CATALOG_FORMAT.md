# Catalog format

The JSON root has integer `schemaVersion` (1) and a `mods` array. Each mod has `id`, `name`, `description`, `author`, `projectUrl`, `icon`, `screenshots`, `license`, `status` and `versions`. The ID uses the loader identifier rules. Project and image links are HTTPS. Use an SPDX license expression where available. Status is `experimental`, `active` or `archived`.

A version has `version`, `minecraftVersions`, `novaVersions`, `client`, `server`, `dependencies`, `downloadUrl` and `sha256`. Version arrays enumerate tested targets. Environment values are `supported`, `unsupported` or `untested`. Dependencies carry Nova `id` and `range` strings. A release URL points to an immutable artifact and SHA-256 identifies the exact bytes.

The website may eventually read a reviewed index at build time and render plain text with external links. A future launcher can show version details and provenance and open the project page on explicit user action. Catalog entries remain data. The current implementation performs no download, unpacking or execution. The [synthetic fixture](examples/sample-index.json) illustrates the record shape.
