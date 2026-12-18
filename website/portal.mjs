import { guides } from './docs-content.mjs';
import { systems } from './system-reference.mjs';

const slug = title => title.toLowerCase().replace(/[^a-z0-9]+/g, '-').replace(/^-|-$/g, '');

export function createPortal(reference, escape, api = []) {
  const sectionsByCommand = reference.commands.map(command => [
    command.name, command.description, command.examples.join('\n'), command
  ]);
  const articles = guides.map(([key, title, description, sections]) => ({
    key, title, description, sections: key === 'cli' ? sectionsByCommand : sections
  }));
  const cliSource = 'nova-devtools/src/main/java/dev/nova/devtools/NovaCli.java';
  const cliTests = 'integration-tests/src/test/java/dev/nova/integration/NovaCliTests.java';
  const advancedTests = 'integration-tests/src/test/java/dev/nova/integration/IntegrationTests.java';
  const apiTests = 'nova-runtime/src/test/java/dev/nova/runtime/RuntimeTests.java';
  const top = [
    ...articles,
    { key: 'mdk', title: 'Mod Development Kit', description: 'Build and install the standalone Nova toolchain.',
      sections: [
        ['Build the ZIP', 'Stage the CLI with Gradle, verify the command snapshot and run the packager. SHA-256 is written alongside the candidate.',
          'bash gradlew -PwithDevTools :nova-devtools:stageCli\nnode website/reference.mjs --check\npython scripts/mdk.py --smoke'],
        ['Install in a fresh directory', 'Verify the ZIP SHA-256, extract it, and add the bin directory to PATH. The kit uses an installed JDK 17 and requires neither Gradle nor Python for daily mod development.',
          'nova doctor --verify-mdk\nnova create ExampleMod\ncd ExampleMod\nnova build\nnova test'],
        ['Templates and updates', 'Use hello-world, content, resources or dependency. For the dependency template supply --mod deps/core to graph commands. Update by verifying a new ZIP and switching PATH to its bin directory.'],
        ['Game and debugging', 'The kit can run the simulated development host offline. Real Minecraft requires separately installed game assets and a license. The verified target is the independent offline Windows client.',
          'nova devHost --ticks 3\nnova install --offline\nnova runClient --offline']
      ], sources: ['mdk/README.md', 'scripts/mdk.py', 'scripts/install-mdk.py', 'docs/developers/MDK.md'] },
    { key: 'studio', title: 'NOVA Studio', description: 'Edit a local project with the native Rust workspace and your MDK.',
      sections: [
        ['Build the editor', 'Use Rust and native linker tools. Select an extracted kit in the MDK field or set NOVA_HOME.',
          'cargo build --locked --manifest-path nova-studio-rust/Cargo.toml -p nova-studio'],
        ['Create and save', 'Set the parent directory and project name. Create opens the new source. Use Open / Refresh on existing folders. Save checks for external modifications.'],
        ['Check the project', 'Diagnostics requests compiler checks for the current buffer via LSP. Set dependency paths one per line. Validate, build and test use the CLI and save edits first.'],
        ['Debug and launch', 'Debug captures the first generated dispatch stack in DevHost, then resumes. Interactive stepping is unavailable. RunClient uses the real launcher with offline mode selected by default.']
      ], sources: systems.find(s => s[0] === 'Native Studio')[4] },
    { key: 'compiler', title: 'Compiler', description: 'Follow source from Nova syntax to JVM classes.',
      sections: [
        ['Language and type checking', 'The default entry is one .nova file. The lexer and parser produce an AST, and Checker verifies symbols, types and declarations before code generation.'],
        ['Function and event example', 'Functions declare their parameter types. Events receive parameters from the host. This example comes from examples/06-game-events/src/main.nova.', "mod \"game_events\" {\n    name = \"Game Events\"\n    version = \"1.0.0\"\n}\n\nfn describe(n: int) -> string {\n    if n < 10 {\n        return \"early\"\n    } else if n < 50 {\n        return \"mid\"\n    }\n    return \"late\"\n}\n\non player_join(player) {\n    var visits = 1\n    while visits < 3 {\n        player.send_message(\"Ciao \" + player.name + \" (\" + visits + \")\")\n        visits = visits + 1\n    }\n}\n\non tick(n) {\n    if n == 1 || n == 10 {\n        log(\"phase: \" + describe(n))\n    }\n}\n"],
        ['Module limits', 'Imports and module declarations are recorded as metadata. NOVA2074 warns that an import does not link external functions. Keep executable logic in the entry file.'],
        ['Diagnostics and backend', 'Use nova check for diagnostics and nova build for generated Java and JVM classes. The backend uses the installed Java compiler.',
          'nova check src/main.nova\nnova build']
      ], sources: systems.find(s => s[0] === 'Compiler')[4] },
    { key: 'contribution', title: 'Contribution', description: 'Find the affected subsystem, reproduce it and update source, tests and docs together.',
      sections: [['Local verification', 'Use a complete checkout and JDK 17. Run the loader tests and verify the generated reference before changing build or CLI behavior.',
        'nova test --loader\nnode website/reference.mjs --check\nnode website/api-reference.mjs --check']],
      sources: ['CONTRIBUTING.md', 'docs/PROJECT_FILE_MAP.md', '.github/workflows/website.yml'] },
    { key: 'api', title: 'Public Java API', description: 'Browse public declarations from dev.nova.api. Public JVM visibility does not imply a stable mod extension point.',
      sections: [] },
    { key: 'system', title: 'NOVA System Reference', description: 'Find implementations, verification status, tests and examples by component.',
      sections: [] }
  ];
  const commandPages = reference.commands.map(command => ({
    key: 'cli/' + slug(command.name), title: 'nova ' + command.name, description: command.description,
    sections: [[command.name, command.description, command.examples.join('\n'), command]],
    sources: ['nova-devtools/src/main/java/dev/nova/devtools/CliCommands.java', cliSource, cliTests, ...(command.name === 'fetch' ? ['nova-devtools/src/main/java/dev/nova/devtools/DependencyCache.java'] : []),
      ...(['watch', 'reload', 'devHost'].includes(command.name) ? [advancedTests] : [])]
  }));
  const apiPages = api.map(type => ({
    key: 'api/' + slug(type.qualifiedName.replace(/^dev\.nova\.api\./, '')),
    title: type.qualifiedName.replace(/^dev\.nova\.api\./, ''), description: type.qualifiedName + ' · public ' + type.kind,
    sections: [['Contract and scope', type.docs || 'See the Java declarations below. This public type has no class-level source contract.'],
      ['Compatibility', 'Public Java declaration in the development build. Game hooks and script bindings require separate evidence.'],
      ['Runtime test example', 'Excerpt from RuntimeTests.java using its fixtures and assertions. Test case — ' + type.exampleTitle, type.example],
      ...type.members.map((member, i) => [member.name, member.docs || 'Behavior and edge cases are described in the implementation when present.', member.signature, null, 'member-' + i])],
    sources: [type.source, apiTests]
  }));
  const systemPages = systems.map(([name, status, summary, dependencies, source, tests, example]) => ({
    key: 'system/' + slug(name), title: name, description: summary,
    sections: [['Status', status], ['Dependencies', dependencies]], sources: [...source, ...tests, example]
  }));
  const groups = new Map([['cli', commandPages], ['api', apiPages], ['system', systemPages]]);
  const allArticles = top.flatMap(article => [article, ...(groups.get(article.key) ?? [])]);
  const sourcePaths = new Set(allArticles.flatMap(article => article.sources ?? []));
  const entries = allArticles.flatMap(article => [
    { path: article.key + '/', title: article.title, description: article.description },
    ...article.sections.map(([title, text, code, command, anchor]) => ({
      path: article.key + '/#' + (anchor ?? slug(title)), title: article.title + ' · ' + title,
      description: text,
      terms: [code, ...(command?.options.map(option => option.name + ' ' + option.description) ?? [])].filter(Boolean).join(' ')
    }))
  ]);
  const paths = ['documentation', ...allArticles.map(article => 'documentation/' + article.key)];
  const heading = '<span class="docs-version">Loader ' + escape(reference.loaderVersion) +
    ' · Minecraft ' + escape(reference.minecraft) + '</span>';
  const code = text => '<div class="docs-code"><button type="button" hidden data-copy>Copy code</button><pre><code>' +
    escape(text) + '</code></pre></div>';
  function render(key) {
    const index = allArticles.findIndex(article => article.key === key);
    const selected = allArticles[index];
    const depth = key ? key.split('/').length : 0;
    const base = depth ? '../'.repeat(depth) : './';
    const siteRoot = '../'.repeat(depth + 1);
    const link = article => base + article.key + '/';
    const sidebar = '<details class="docs-menu" open><summary>Browse documentation</summary>' +
      '<nav aria-label="Documentation sections"><a href="' + base + '"' +
      (selected ? '' : ' aria-current="page"') + '>Documentation home</a><ul>' +
      top.map(article => '<li><a href="' + link(article) + '"' +
        (article === selected ? ' aria-current="page"' : '') + '>' + escape(article.title) + '</a></li>').join('') +
      '</ul></nav></details>';
    const search = '<form role="search" class="docs-search" hidden data-search data-base="' + base + '">' +
      '<label for="docs-query">Search documentation</label>' +
      '<input id="docs-query" type="search" placeholder="Try “build” or “Java”" autocomplete="off">' +
      '<p role="status" data-search-status></p><ul data-search-results hidden></ul></form>';
    const crumbs = '<nav aria-label="Breadcrumb" class="docs-crumbs"><ol><li><a href="' + siteRoot +
      '">Home</a></li><li>' + (selected ? '<a href="' + base +
      '">Documentation</a></li><li aria-current="page">' + escape(selected.title) : 'Documentation') + '</li></ol></nav>';
    const intro = selected ? selected.description : 'Install NOVA, create a mod, or find the commands and architecture behind the loader.';
    let content;
    if (selected) {
      const sections = selected.sections.map(([title, text, sample, command, anchor]) => {
        const commandDetails = command ? '<p><code>' + escape('nova ' + command.name +
          (command.arguments ? ' ' + command.arguments : '') + (command.options.length ? ' [options]' : '')) + '</code></p>' +
          (command.options.length ? '<dl class="docs-options">' + command.options.map(option => '<dt><code>' +
            escape(option.name + (option.value ? ' ' + option.value : '')) + '</code></dt><dd>' +
            escape(option.description) + '</dd>').join('') + '</dl>' : '') : '';
        return '<section><h2 id="' + (anchor ?? slug(title)) + '">' + escape(title) + '</h2><p>' + escape(text) + '</p>' +
          commandDetails + (sample ? code(sample) : '') +
          (command ? '<p><strong>Expected output</strong> — ' + escape(command.output) +
            '</p><p><strong>Exit codes</strong> — ' + escape(command.errors) + '</p>' : '') + '</section>';
      }).join('');
      const figure = key === 'architecture' ? '<figure><img src="' + siteRoot +
        'assets/loader-flow.svg" alt="Nova CLI passes compiled projects to the launcher. Nova runtime loads mods before Minecraft." width="750" height="150"></figure>' : '';
      const previous = allArticles[index - 1];
      const next = allArticles[index + 1];
      const exitNote = key === 'cli' ? '<p>Exit code 0 indicates success. Use command-specific help for the detailed requirements.</p>' : '';
      const group = groups.get(key);
      const listing = group ? '<ul>' + group.map(article => '<li><a href="' + link(article) +
        '">' + escape(article.title) + '</a></li>').join('') + '</ul>' : '';
      const sources = selected.sources?.length ? '<section><h2>Source, tests and examples</h2><ul>' +
        selected.sources.map(file => '<li><a href="' + siteRoot + 'reference-source/' + escape(file) +
          '.txt">' + escape(file) + '</a></li>').join('') + '</ul></section>' : '';
      content = figure + exitNote + listing + sections + sources + '<nav aria-label="Previous and next pages" class="docs-pagination">' +
        (previous ? '<a rel="prev" href="' + link(previous) + '">← ' + escape(previous.title) + '</a>' :
          '<a rel="prev" href="' + base + '">← Documentation</a>') +
        (next ? '<a rel="next" href="' + link(next) + '">' + escape(next.title) + ' →</a>' : '') + '</nav>';
    } else {
      content = '<div class="docs-topics">' + top.map(article => '<a href="' + link(article) +
        '"><strong>' + escape(article.title) + '</strong><span>' + escape(article.description) + '</span></a>').join('') + '</div>';
    }
    return {
      title: selected?.title ?? 'Documentation', description: intro,
      body: '<div class="wrap docs-shell"><aside>' + sidebar + '</aside><div class="docs-main">' +
        crumbs + search + heading + '<article><h1>' + escape(selected?.title ?? 'Documentation') +
        '</h1><p class="lede">' + escape(intro) + '</p>' + content +
        '</article><p role="status" class="docs-copy-status" data-copy-status></p></div></div>' +
        '<script type="module" src="' + siteRoot + 'assets/docs.js"></script>'
    };
  }
  return { paths, entries, render, sourcePaths };
}
