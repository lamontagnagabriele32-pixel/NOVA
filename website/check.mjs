import { readFile, stat } from 'node:fs/promises';
import assert from 'node:assert/strict';
import { createPortal } from './portal.mjs';
import { renderReference } from './reference.mjs';
import { searchDocs } from './assets/docs.js';
import { checkSystemFiles, renderFileMap } from './system-reference.mjs';

const out = new URL('dist/', import.meta.url);
const source = name => readFile(new URL(name, import.meta.url), 'utf8');
const pages = JSON.parse(await source('pages.json'));
const reference = JSON.parse(await source('cli-reference.json'));
assert.equal((await source('../NOVA_CLI_REFERENCE.md')).replace(/\r\n/g, '\n'), renderReference(reference));
const api = JSON.parse(await source('api-reference.json'));
const portal = createPortal(reference, String, api);
await checkSystemFiles(new URL('../', import.meta.url));
assert.equal((await source('../docs/PROJECT_FILE_MAP.md')).replace(/\r\n/g, '\n'), renderFileMap());
const keys = new Set(['', ...Object.keys(pages), ...portal.paths]);
const allHtml = new Map();
for (const key of keys) {
  const page = new URL((key ? key + '/' : '') + 'index.html', out);
  const html = await readFile(page, 'utf8');
  allHtml.set(page.href, html);
  assert.equal([...html.matchAll(/<h1>/g)].length, 1, page.pathname);
  assert.match(html, /<meta name="description" content="[^"]+"/);
  assert.match(html, /<meta property="og:title"/);
  assert.match(html, /<main id="main-content">/);
  if (key.startsWith('documentation')) {
    assert.match(html, /aria-label="Documentation sections"/);
    assert.match(html, /aria-label="Breadcrumb"/);
    assert.match(html, /Search documentation/);
    if (key !== 'documentation') assert.match(html, /rel="prev"/);
  }
}
const checked = new Set();
async function checkLink(href, page) {
  assert.ok(!href.includes('your-org'), href);
  if (href.startsWith('https://')) return;
  const target = new URL(href, page);
  assert.ok(target.href.startsWith(out.href), href);
  if (checked.has(target.href)) return;
  checked.add(target.href);
  const fragment = target.hash.slice(1);
  target.hash = '';
  const file = target.pathname.endsWith('/') ? new URL('index.html', target) : target;
  assert.ok((await stat(file)).isFile(), file.pathname);
  if (fragment) {
    const html = allHtml.get(file.href);
    assert.ok(html?.includes('id="' + fragment + '"'), href);
  }
}
for (const [page, html] of allHtml) {
  for (const [, href] of html.matchAll(/(?:href|src)="([^"]+)"/g)) await checkLink(href, page);
}
const docsRoot = new URL('documentation/', out);
const search = JSON.parse(await readFile(new URL('search.json', docsRoot), 'utf8'));
assert.deepEqual(search, JSON.parse(JSON.stringify(portal.entries)));
assert.match(searchDocs(search, 'runClient offline')[0].path, /^cli\/#runclient$/);
assert.deepEqual(searchDocs(search, 'no_such_nova_capability'), []);
for (const entry of search) await checkLink(entry.path, docsRoot);

const docsHtml = allHtml.get(new URL('cli/index.html', docsRoot).href);
for (const command of reference.commands) {
  const page = allHtml.get(new URL('cli/' + command.name.toLowerCase() + '/index.html', docsRoot).href);
  assert.ok(page.includes('reference-source/'));
  assert.ok(docsHtml.includes('id="' + command.name.toLowerCase() + '"'));
  for (const option of command.options) assert.ok(page.includes(option.name));
  for (const example of command.examples) {
    const words = example.split(/\s+/);
    assert.deepEqual(words.slice(0, 2), ['nova', command.name]);
    const flags = words.filter(word => word.startsWith('--'));
    assert.ok(flags.every(flag => command.options.some(option => option.name === flag)), example);
  }
}
for (const path of portal.sourcePaths) assert.equal(await source('../' + path), await source('dist/reference-source/' + path + '.txt'));
assert.ok(allHtml.get(new URL('compiler/index.html', docsRoot).href).includes((await source('../examples/06-game-events/src/main.nova')).replace(/\r\n/g, '\n').replaceAll('&', '&amp;').replaceAll('<', '&lt;').replaceAll('>', '&gt;').replaceAll('"', '&quot;')));
for (const type of api) {
  assert.ok(type.example && type.exampleTitle, type.qualifiedName);
  assert.ok(type.members.every(member => member.signature.length > 0));
}
const download = await readFile(new URL('download/index.html', out), 'utf8');
assert.doesNotMatch(download, /<a[^>]+(?:download=|href="[^"]+\.(zip|jar|exe)")/i);
const robots = await readFile(new URL('robots.txt', out), 'utf8');
const sitemap = await readFile(new URL('sitemap.xml', out), 'utf8');
assert.equal([...sitemap.matchAll(/<loc>/g)].length, robots.includes('Sitemap:') ? keys.size : 0);
console.log('Verified ' + keys.size + ' pages, navigation, documentation search and CLI examples.');
