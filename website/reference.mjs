import { execFileSync } from 'node:child_process';
import { readFile, writeFile } from 'node:fs/promises';
import { fileURLToPath } from 'node:url';
import path from 'node:path';

const jsonFile = new URL('cli-reference.json', import.meta.url);
const markdownFile = new URL('../NOVA_CLI_REFERENCE.md', import.meta.url);

export function renderReference(reference) {
  const lines = [
    '# NOVA CLI reference', '',
    'Generated from the same command definitions as terminal help. ' +
    'Loader ' + reference.loaderVersion + ' · Minecraft ' + reference.minecraft + '.',
    '',
    'Install the CLI with the [installation guide](INSTALLATION.md). Command names are case-insensitive. Options are case-sensitive.',
    '', 'Use `nova help COMMAND` for details.',
    '', 'An exit code of 0 means success unless a command documents otherwise.', ''
  ];
  for (const command of reference.commands) {
    lines.push('## ' + command.name, '', command.description, '',
      '`nova ' + command.name + (command.arguments ? ' ' + command.arguments : '') +
        (command.options.length ? ' [options]' : '') + '`', '');
    for (const option of command.options) {
      lines.push('- `' + option.name + (option.value ? ' ' + option.value : '') + '` — ' + option.description);
    }
    if (command.options.length) lines.push('');
    lines.push('~~~text', ...command.examples, '~~~', '',
      '**Expected output** — ' + command.output, '', '**Errors and exit codes** — ' + command.errors, '');
  }
  return lines.join('\n');
}

const mode = process.argv[2];
if (process.argv[1] && path.resolve(process.argv[1]) === fileURLToPath(import.meta.url)) {
  if (!['--refresh', '--check'].includes(mode)) throw new Error('Choose --refresh or --check.');
  const executable = process.env.NOVA_JAVA || (process.env.JAVA_HOME
    ? path.join(process.env.JAVA_HOME, 'bin', process.platform === 'win32' ? 'java.exe' : 'java')
    : 'java');
  const classpath = path.join(fileURLToPath(new URL('../build/cli/lib/', import.meta.url)), '*');
  const raw = execFileSync(executable, ['-cp', classpath, 'dev.nova.devtools.NovaCli', 'help', '--json'], { encoding: 'utf8' });
  const live = JSON.parse(raw);
  const serialize = reference => JSON.stringify({
    loaderVersion: reference.loaderVersion, minecraft: reference.minecraft, commands: reference.commands
  }, null, 2) + '\n';
  const snapshot = serialize(live);
  const markdown = renderReference(live);
  if (mode === '--refresh') {
    await writeFile(jsonFile, snapshot);
    await writeFile(markdownFile, markdown);
  } else {
    const normalize = text => text.replace(/\r\n/g, '\n');
    if (normalize(await readFile(jsonFile, 'utf8')) !== snapshot ||
        normalize(await readFile(markdownFile, 'utf8')) !== markdown) {
      throw new Error('CLI documentation is stale. Run node website/reference.mjs --refresh after staging the CLI.');
    }
  }
  console.log('CLI reference ' + (mode === '--check' ? 'matches the live CLI' : 'updated'));
}
