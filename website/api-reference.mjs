import { execFileSync } from 'node:child_process';
import { readFile, writeFile } from 'node:fs/promises';
import path from 'node:path';
import { fileURLToPath } from 'node:url';

const root = fileURLToPath(new URL('../', import.meta.url));
const executable = process.env.NOVA_JAVA || (process.env.JAVA_HOME
  ? path.join(process.env.JAVA_HOME, 'bin', process.platform === 'win32' ? 'java.exe' : 'java') : 'java');
const mode = process.argv[2];
if (!['--refresh', '--check'].includes(mode)) throw new Error('Choose --refresh or --check.');
const data = execFileSync(executable, ['-Dfile.encoding=UTF-8', '-cp', path.join(root, 'build/cli/lib/*'),
  path.join(root, 'scripts/ApiInventory.java'), root], { encoding: 'utf8' });
const suite = (await readFile(path.join(root, 'nova-runtime/src/test/java/dev/nova/runtime/RuntimeTests.java'), 'utf8')).replace(/\r\n/g, '\n');
const tests = [...suite.matchAll(/^        test\("([^"]+)", \(\) -> \{\n([\s\S]*?)^        }\);/gm)];
const examples = {
  'content descriptors': ['ContentPack', 'ContentUpdate'],
  'Java event payloads': ['Event', 'SimpleEvent', 'NovaPlayer', 'ChatEvent', 'TickEvent', 'PlayerEvent', 'ItemEvent', 'ScreenEvent', 'BlockEvent', 'BlockPos', 'EntityEvent'],
  'event subscriptions': ['EventBus'],
  'directory mod config': ['ModContext', 'Json'],
  'manifest parses': ['ModManifest'],
  'version ordering': ['Version', 'VersionRange'],
  'applied patch': ['Nova', 'ProgramHost', 'NovaProgram'],
  'resource pack reload': ['ResourceManager']
};
const inventory = JSON.parse(data).map(type => {
  const name = type.qualifiedName.split('.')[3];
  const prefix = Object.keys(examples).find(key => examples[key].includes(name));
  const test = tests.find(([, title]) => prefix && title.startsWith(prefix));
  if (!test) throw new Error('Missing API example for ' + name);
  return { ...type, exampleTitle: test[1], example: test[2].replace(/^            /gm, '').trimEnd() };
});
const canonical = JSON.stringify(inventory, null, 2) + '\n';
const output = new URL('api-reference.json', import.meta.url);
if (mode === '--refresh') await writeFile(output, canonical);
else if ((await readFile(output, 'utf8')).replace(/\r\n/g, '\n') !== canonical) {
  throw new Error('Public API snapshot is stale. Run node website/api-reference.mjs --refresh.');
}
console.log('Public API reference ' + (mode === '--refresh' ? 'updated' : 'matches Java source'));
