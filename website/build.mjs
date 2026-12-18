import { cp, mkdir, readFile, writeFile } from 'node:fs/promises';
import { createPortal } from './portal.mjs';

const dir = new URL('./', import.meta.url);
const out = new URL('dist/', dir);
const json = async name => JSON.parse(await readFile(new URL(name, dir), 'utf8'));
const pages = await json('pages.json');
const config = await json('site.config.json');
const escape = value => String(value).replace(/[&<>"']/g, character => ({
  '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;', "'": '&#39;'
})[character]);
function publicUrl(value) {
  if (!value) return '';
  const url = new URL(value);
  if (url.protocol !== 'https:' || url.username || url.password || url.search || url.hash) {
    throw new Error('Use a public HTTPS base URL without credentials, query or fragment.');
  }
  return url.href.replace(/\/+$/, '');
}
const portal = createPortal(await json('cli-reference.json'), escape, await json('api-reference.json'));
const site = publicUrl(process.env.NOVA_SITE_URL || config.siteUrl);
const repository = publicUrl(process.env.NOVA_REPOSITORY_URL || config.repositoryUrl);
const route = key => key ? key + '/' : '';
const primary = ['features', 'download', 'documentation', 'developers', 'community'];
const secondary = ['about', 'mods', 'compatibility', 'roadmap', 'faq', 'contact', 'platform-integration', 'it'];
const label = key => key === 'it' ? 'Italiano' : key === 'documentation/mdk' ? 'MDK guide' : key === 'documentation/studio' ? 'Rust Studio' : pages[key][0];
const list = (keys, prefix, active) => keys.map(key =>
  '<li><a href="' + prefix + route(key) + '"' +
  (key === active ? ' aria-current="page"' : '') + '>' + escape(label(key)) + '</a></li>'
).join('');
const sourceLink = repository ? '<li><a href="' + escape(repository) + '">Source repository</a></li>' : '';
const pageLinks = (keys, prefix) => '<div class="actions">' + keys.map(key =>
  '<a class="button" href="' + prefix + route(key) + '">' + escape(label(key)) + '</a>'
).join('') + '</div>';

function layout(key, title, description, body) {
  const prefix = key ? '../'.repeat(key.split('/').length) : './';
  const active = key.startsWith('documentation/') ? 'documentation' : key;
  const url = site && site + '/' + route(key);
  const name = key ? title + ' | NOVA' : 'NOVA — Independent Minecraft Mod Loader';
  return '<!doctype html><html lang="' + (key === 'it' ? 'it' : 'en') + '"><head>' +
    '<meta charset="utf-8"><meta name="viewport" content="width=device-width, initial-scale=1">' +
    '<title>' + escape(name) + '</title><meta name="description" content="' + escape(description) + '">' +
    '<meta property="og:site_name" content="NOVA"><meta property="og:type" content="website">' +
    '<meta property="og:title" content="' + escape(name) + '"><meta property="og:description" content="' + escape(description) + '">' +
    (site ? '<link rel="canonical" href="' + escape(url) + '"><meta property="og:url" content="' + escape(url) +
      '"><meta property="og:image" content="' + escape(site + '/assets/nova-social.png') +
      '"><meta property="og:image:alt" content="NOVA — Independent Minecraft Mod Loader">' : '') +
    '<link rel="icon" type="image/svg+xml" href="' + prefix + 'assets/nova-icon.svg">' +
    '<link rel="stylesheet" href="' + prefix + 'assets/site.css"></head><body>' +
    '<a class="skip" href="#main-content">' + (key === 'it' ? 'Vai al contenuto' : 'Skip to content') + '</a>' +
    '<header><div class="wrap header-inner"><a class="brand" href="' + prefix +
    '"><img src="' + prefix + 'assets/nova-icon.svg" width="36" height="36" alt="">NOVA</a>' +
    '<nav lang="en" aria-label="Primary"><ul>' + list(primary, prefix, active) + '</ul></nav></div></header>' +
    '<main id="main-content">' + body + '</main><footer lang="en"><div class="wrap">' +
    '<ul class="foot-links">' + list(secondary, prefix, key) + sourceLink + '</ul>' +
    '<p>NOVA is an independent project for Minecraft: Java Edition.</p></div></footer></body></html>\n';
}
const home =
  '<div class="hero"><div class="wrap hero-inner"><div><p class="eyebrow">Minecraft: Java Edition · In development</p>' +
  '<h1>An independent Minecraft mod loader.</h1><p class="lede">NOVA brings mod discovery, dependency checks and a dedicated runtime together for developers building a new modding ecosystem.</p>' +
  '<div class="actions"><a class="button primary" href="./getting-started/">Start from source</a><a class="button" href="./roadmap/">Follow development</a></div>' +
  '</div><img src="./assets/hero.svg" alt="" width="640" height="510"></div></div>' +
  '<section class="wrap"><h2>From project to game</h2><div class="grid">' +
  '<div class="card"><h3>Define a mod</h3><p>Describe its identity, loader range and dependencies in a project manifest.</p></div>' +
  '<div class="card"><h3>Resolve dependencies</h3><p>Check the graph before initialization and see why a project cannot load.</p></div>' +
  '<div class="card"><h3>Load in Minecraft</h3><p>The bootstrap initializes the runtime before handing over to the Minecraft client.</p></div></div>' +
  pageLinks(['features', 'developers'], './') + '</section>' +
  '<section class="wrap split"><div class="card"><h2>Development preview</h2><p>Evaluate the offline Minecraft 1.20.1 client path with Java 17 and try the sample mods from source.</p>' +
  pageLinks(['download', 'compatibility'], './') + '</div><div class="card"><h2>Build with us</h2><p>Explore the mod workflow, help verify game hooks and follow plans for distribution.</p>' +
  pageLinks(['documentation', 'community', 'roadmap'], './') + '</div></section>';

await mkdir(new URL('assets/', out), { recursive: true });
await cp(new URL('assets/', dir), new URL('assets/', out), { recursive: true });
for (const file of ['nova-icon.svg', 'nova-social.png']) {
  await cp(new URL('../branding/assets/' + file, dir), new URL('assets/' + file, out));
}
await cp(new URL('../docs/images/loader-flow.svg', dir), new URL('assets/loader-flow.svg', out));
await writeFile(new URL('index.html', out), layout('', 'Home', 'NOVA is an independent Minecraft: Java Edition mod loader in development.', home));
for (const [key, [title, description, sections, links]] of Object.entries(pages)) {
  if (key === 'documentation') continue;
  await mkdir(new URL(route(key), out), { recursive: true });
  const body = '<div class="page-head"><div class="wrap"><h1>' + escape(title) +
    '</h1><p class="lede">' + escape(description) + '</p></div></div><div class="wrap"><article class="section-copy">' +
    sections.map(([heading, copy, command]) => '<section><h2>' + escape(heading) + '</h2><p>' +
      escape(copy) + '</p>' + (command ? '<pre><code>' + escape(command) + '</code></pre>' : '') + '</section>').join('') +
    '</article><section>' + pageLinks(links, '../') + '</section></div>';
  await writeFile(new URL(route(key) + 'index.html', out), layout(key, title, description, body));
}
for (const key of portal.paths) {
  const page = portal.render(key.split('/').slice(1).join('/'));
  await mkdir(new URL(route(key), out), { recursive: true });
  await writeFile(new URL(route(key) + 'index.html', out), layout(key, page.title, page.description, page.body));
}
for (const path of portal.sourcePaths) {
  const target = new URL('reference-source/' + path + '.txt', out);
  await mkdir(new URL('./', target), { recursive: true });
  await cp(new URL('../' + path, dir), target);
}
await writeFile(new URL('documentation/search.json', out), JSON.stringify(portal.entries));
const keys = [...new Set(['', ...Object.keys(pages), ...portal.paths])];
const sitemap = '<?xml version="1.0" encoding="UTF-8"?>\n<urlset xmlns="http://www.sitemaps.org/schemas/sitemap/0.9">' +
  (site ? keys.map(key => '\n  <url><loc>' + escape(site + '/' + route(key)) + '</loc></url>').join('') : '') +
  '\n</urlset>\n';
await writeFile(new URL('sitemap.xml', out), sitemap);
await writeFile(new URL('robots.txt', out), site ? 'User-agent: *\nAllow: /\nSitemap: ' + site + '/sitemap.xml\n' : 'User-agent: *\nDisallow: /\n');
await writeFile(new URL('.nojekyll', out), '');
console.log('Built ' + keys.length + ' pages in website/dist.');
