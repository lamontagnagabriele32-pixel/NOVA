"""Check relative file links and local heading fragments in the launch documentation."""
from pathlib import Path
from urllib.parse import unquote, urlsplit
import re

ROOT = Path(__file__).resolve().parents[1]
ROOT_GUIDES = """README README.it CONTRIBUTING CODE_OF_CONDUCT SECURITY SUPPORT FAQ ROADMAP
CHANGELOG COMPATIBILITY INSTALLATION DEVELOPMENT ARCHITECTURE MODDING_GUIDE TROUBLESHOOTING
RELEASE_POLICY GOVERNANCE COMMUNITY_GUIDELINES NOVA_PUBLIC_READINESS NOVA_KNOWN_ISSUES
NOVA_COMPATIBILITY_MATRIX NOVA_RELEASE_CHECKLIST NOVA_PLATFORM_INTEGRATION_STATUS
NOVA_COMPLETE_PUBLIC_LAUNCH_PACKAGE NOVA_ENGINEERING_REPORT NOVA_CLI_REFERENCE NOVA_DOCUMENTATION_STATUS
NOVA_PERFORMANCE_REPORT NOVA_TEST_REPORT NOVA_ARCHITECTURE_REPORT""".split()
paths = [ROOT / f"{name}.md" for name in ROOT_GUIDES]
for folder in ("branding", "community", "marketing", "mods", "PUBLIC_LAUNCH"):
    paths.extend((ROOT / folder).rglob("*.md"))
paths.extend((ROOT / "docs").glob("*/README*.md"))
paths.extend((ROOT / "docs/platform-integration").glob("*.md"))
paths.extend(ROOT / file for file in (
    "docs/index.md", "docs/PROJECT_FILE_MAP.md", "docs/FINAL_ENGINEERING_REPORT.md",
    "docs/developers/MDK.md", "docs/developers/LANGUAGE.md", "nova-studio-rust/README.md", "mdk/README.md", "docs/architecture/BASELINE.md", "docs/architecture/DEPENDENCIES.md",
    "docs/getting-started/first-mod.md", "docs/mod-distribution/METADATA.md", "website/README.md",
    *(f"examples/{example}/README.md" for example in
      ("hello-world", "content-example", "advanced-example", "mod-template", "metadata-fixtures")),
))

def markdown(file):
    return re.sub(r"(?ms)^[ \t]*\x60{3,}.*?^[ \t]*\x60{3,}[^\n]*", "",
                  file.read_text(encoding="utf-8"))

def heading_ids(file):
    ids = set()
    for title in re.findall(r"(?m)^#{1,6}\s+(.+?)\s*#*\s*$", markdown(file)):
        slug = re.sub(r"[^\w\s-]", "", title.lower()).replace(" ", "-")
        candidate = slug
        suffix = 0
        while candidate in ids:
            suffix += 1
            candidate = f"{slug}-{suffix}"
        ids.add(candidate)
    return ids

errors = []
for file in sorted(set(paths)):
    if not file.is_file():
        errors.append(f"Missing document: {file.relative_to(ROOT)}")
        continue
    for match in re.finditer(r"\[[^\]\n]+\]\((<[^>\n]+>|[^)\s]+)\)", markdown(file)):
        link = urlsplit(match[1].strip("<>"))
        if link.scheme or link.netloc:
            continue
        target = (file.parent / unquote(link.path)).resolve() if link.path else file
        if not target.is_relative_to(ROOT) or not target.exists():
            errors.append(f"{file.relative_to(ROOT)}: missing {match[1]}")
        elif link.fragment and target.suffix.lower() == ".md" and unquote(link.fragment) not in heading_ids(target):
            errors.append(f"{file.relative_to(ROOT)}: missing heading {match[1]}")
if errors:
    raise SystemExit("\n".join(errors))
print(f"Verified internal links in {len(set(paths))} launch documents")
