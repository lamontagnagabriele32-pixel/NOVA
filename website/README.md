# NOVA website

The dependency-free static build uses Node.js 22+ and writes to `website/dist/`. From the repository root:

```sh
npm --prefix website run build
npm --prefix website test
npm --prefix website run preview
```

Open http://127.0.0.1:8000/documentation/. Page copy lives in [pages.json](pages.json), with the homepage and shared layout in [build.mjs](build.mjs).

## Documentation portal

Open `/documentation/` from the main navigation. Guides are authored in [docs-content.mjs](docs-content.mjs). The command reference, its options and its examples come from the [CLI snapshot](cli-reference.json). After staging the CLI, run `node website/reference.mjs --refresh` to regenerate the JSON and root Markdown reference, and `node website/reference.mjs --check` to detect drift. Serve the site over local HTTP for search and clipboard support.

Run `node website/api-reference.mjs --refresh` after public API changes. Run `node website/system-map.mjs` after changing the system catalog. Rebuild before testing so the embedded source files match the checkout. The build validates the public links and makes no deployment.

## Hosting

Set `NOVA_SITE_URL` to the final HTTPS origin and path (including the repository path for a GitHub project site) and `NOVA_REPOSITORY_URL` to the public source repository before building. The same settings can be supplied in [site.config.json](site.config.json). Local builds omit canonical URLs and social image URLs, and block crawlers. The configured build emits canonical URLs, Open Graph image metadata, sitemap entries and a robots sitemap reference. A blank repository URL disables the source link.

The repository website workflow builds and validates without deployment. After authorization, use a GitHub Pages deployment workflow with Pages as the publishing source, or upload the **contents** of `website/dist/` to a static host. Rebuild and test with the approved URL, then validate a nested page, the sitemap and social preview at that location. The build has no forms, tracking or remote JavaScript.

[GitHub Pages custom workflow documentation](https://docs.github.com/en/pages/getting-started-with-github-pages/using-custom-workflows-with-github-pages) explains artifact upload and the protected publishing environment.
