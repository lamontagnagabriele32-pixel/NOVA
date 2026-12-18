export function searchDocs(entries, input) {
  const words = input.toLowerCase().match(/[a-z0-9_]+/g) ?? [];
  if (!words.length) return [];
  const ranked = entries.flatMap(entry => {
    const title = entry.title.toLowerCase();
    const content = (entry.description + ' ' + (entry.terms ?? '')).toLowerCase();
    if (!words.every(word => title.includes(word) || content.includes(word))) return [];
    return [{ entry, score: words.filter(word => title.includes(word)).length }];
  });
  return ranked.sort((a, b) => b.score - a.score).slice(0, 8).map(match => match.entry);
}

if (typeof document !== 'undefined') {
  const menu = document.querySelector('.docs-menu');
  if (window.matchMedia('(max-width: 780px)').matches) menu.open = false;
  const form = document.querySelector('[data-search]');
  const field = form.querySelector('input');
  const status = form.querySelector('[data-search-status]');
  const results = form.querySelector('[data-search-results]');
  let index;
  let sequence = 0;
  form.hidden = false;
  form.addEventListener('submit', event => event.preventDefault());
  field.addEventListener('input', async () => {
    const now = ++sequence;
    const query = field.value.trim();
    results.hidden = true;
    results.replaceChildren();
    status.textContent = '';
    if (!query) return;
    try {
      index ??= fetch(new URL(form.dataset.base + 'search.json', window.location.href))
        .then(response => {
          if (!response.ok) throw new Error('Search index unavailable');
          return response.json();
        });
      const entries = await index;
      if (now !== sequence) return;
      const matches = searchDocs(entries, query);
      for (const match of matches) {
        const item = document.createElement('li');
        const link = document.createElement('a');
        link.href = form.dataset.base + match.path;
        link.textContent = match.title;
        item.append(link);
        results.append(item);
      }
      results.hidden = matches.length === 0;
      status.textContent = matches.length ? matches.length + ' results' : 'No matching sections';
    } catch {
      index = undefined;
      if (now === sequence) status.textContent = 'Search is unavailable. Browse documentation using the navigation.';
    }
  });

  const copyStatus = document.querySelector('[data-copy-status]');
  for (const button of document.querySelectorAll('[data-copy]')) {
    button.hidden = false;
    button.addEventListener('click', async () => {
      const code = button.parentElement.querySelector('code');
      try {
        await navigator.clipboard.writeText(code.textContent);
        button.textContent = 'Copied';
        copyStatus.textContent = 'Code copied to clipboard.';
        setTimeout(() => { button.textContent = 'Copy code'; }, 1600);
      } catch {
        const range = document.createRange();
        range.selectNodeContents(code);
        const selection = window.getSelection();
        selection.removeAllRanges();
        selection.addRange(range);
        copyStatus.textContent = 'Code selected. Use your system’s copy shortcut.';
      }
    });
  }
}
