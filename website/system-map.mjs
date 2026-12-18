import { writeFile } from 'node:fs/promises';
import { checkSystemFiles, renderFileMap } from './system-reference.mjs';

const root = new URL('../', import.meta.url);
await checkSystemFiles(root);
await writeFile(new URL('docs/PROJECT_FILE_MAP.md', root), renderFileMap());
console.log('System paths and project file map updated');
