import { createServer } from 'node:http';
import { readFile } from 'node:fs/promises';
import path from 'node:path';
import { fileURLToPath } from 'node:url';

const root = fileURLToPath(new URL('./dist/', import.meta.url));
const port = Number(process.argv[2] ?? 8000);
const types = new Map([
  ['.html', 'text/html; charset=utf-8'],
  ['.css', 'text/css; charset=utf-8'],
  ['.js', 'text/javascript; charset=utf-8'],
  ['.json', 'application/json; charset=utf-8'],
  ['.xml', 'application/xml; charset=utf-8'],
  ['.svg', 'image/svg+xml'],
  ['.png', 'image/png'],
]);

createServer(async (request, response) => {
  try {
    const route = new URL(request.url, 'http://127.0.0.1');
    const decoded = decodeURIComponent(route.pathname);
    const file = path.resolve(root, '.' + decoded + (decoded.endsWith('/') ? 'index.html' : ''));
    const relative = path.relative(root, file);
    if (relative.startsWith('..') || path.isAbsolute(relative)) {
      response.writeHead(404).end('Not found');
      return;
    }
    const body = await readFile(file);
    response.writeHead(200, {
      'Content-Type': types.get(path.extname(file)) ?? 'text/plain; charset=utf-8',
      'Cache-Control': 'no-store',
    }).end(body);
  } catch (error) {
    if (error.code === 'EISDIR') {
      const url = new URL(request.url, 'http://127.0.0.1');
      response.writeHead(302, { Location: url.pathname + '/' + url.search }).end();
    } else {
      response.writeHead(404).end('Not found');
    }
  }
}).listen(port, '127.0.0.1', () => console.log('NOVA preview at http://127.0.0.1:' + port + '/documentation/'));
