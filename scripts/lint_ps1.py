#!/usr/bin/env python3
"""Static sanity checks for the PowerShell scripts. THIS IS NOT A POWERSHELL PARSER and does not prove the scripts work.
It only catches: unbalanced delimiters, non-ASCII bytes (Windows PowerShell 5.1 reads BOM-less UTF-8 as ANSI), assignment to
automatic variables, 'foreach(...){...} | cmd' (a statement cannot be piped), $ErrorActionPreference='Stop' combined with
'2>&1' on a native command (PS 5.1 turns stderr lines into terminating errors), and empty-string native arguments built with -join
(Windows PowerShell 5.1 drops empty arguments)."""
import glob, os, re, sys
ROOT = os.path.abspath(os.path.join(os.path.dirname(__file__), ".."))
AUTO = {"args", "input", "error", "host", "pid", "home", "pwd", "true", "false", "matches", "this"}
ALIASES = set("""r h ri rm rd rv sc sl ac cd cat cp mv ls dir echo kill man ps pwd sort type where write sleep gc gi gm gp gu gv ise fl ft fw iex ii
ihy nal nv oh popd pushd rni rvpa sal saps sasv select set si spps spsv start tee clc clear cls copy del erase md mkdir move rmdir ren rename
compare diff group measure foreach history icm ipmo icv gal gcm gdr gjb gl gsv gwmi epal epcsv fc ogv sv sp sls""".split())
problems = []

def strip(src):
    """Remove comments and string contents so delimiter counting is not fooled. Handles ' ", here-strings and `-escapes."""
    out, i, n = [], 0, len(src)
    while i < n:
        c = src[i]
        if c == "<" and src.startswith("<#", i):
            j = src.find("#>", i); i = n if j < 0 else j + 2; continue
        if c == "#":
            while i < n and src[i] != "\n": i += 1
            continue
        if c == "@" and i + 1 < n and src[i + 1] in "\"'" and re.match(r"@[\"']\s*\n", src[i:i + 4] + "\n"):
            q = src[i + 1]; j = src.find("\n" + q + "@", i); i = n if j < 0 else j + 3; out.append('""'); continue
        if c in "\"'":
            q = c; i += 1
            while i < n and src[i] != q:
                if q == '"' and src[i] == "`": i += 1
                i += 1
            i += 1; out.append('""'); continue
        out.append(c); i += 1
    return "".join(out)

for path in sorted(glob.glob(os.path.join(ROOT, "scripts", "*.ps1"))):
    rel = os.path.relpath(path, ROOT)
    raw = open(path, "rb").read()
    if raw.startswith(b"\xef\xbb\xbf"): pass
    elif any(b > 127 for b in raw): problems.append(f"{rel}: non-ASCII bytes without BOM (PS 5.1 would misread them)")
    src = raw.decode("utf-8", "replace")
    code = strip(src)
    for o, c in ("()", "{}", "[]"):
        if code.count(o) != code.count(c): problems.append(f"{rel}: unbalanced '{o}{c}' ({code.count(o)} vs {code.count(c)})")
    for m in re.finditer(r"(?<![\w$])\$(\w+)\s*=(?!=)", code):
        if m.group(1).lower() in AUTO: problems.append(f"{rel}: assignment to automatic variable ${m.group(1)}")
    for m in re.finditer(r"^\s*function\s+([\w-]+)", code, re.M | re.I):
        if m.group(1).lower() in ALIASES: problems.append(f"{rel}: function '{m.group(1)}' is shadowed by a built-in alias (e.g. R = Invoke-History): rename it")
    if "--allow-any-java" in "\n".join(l for l in src.splitlines() if not l.lstrip().startswith("#")):
        problems.append(f"{rel}: must not use --allow-any-java (the Java 17 requirement may not be bypassed)")
    if re.search(r"^\s*\}\s*\|", code, re.M): problems.append(f"{rel}: a line starting with a closing brace then a pipe (a foreach/if statement cannot be piped; wrap in $(...) or assign first)")
    if re.search(r"\$ErrorActionPreference\s*=\s*[\"']Stop[\"']", src) and "2>&1" in code and "Start-Process" not in code:
        problems.append(f"{rel}: ErrorActionPreference=Stop with 2>&1 on a native command (stderr becomes a terminating error in PS 5.1)")
    for m in re.finditer(r"-(?:cp|classpath)\s+\(\s*\$\w+\s+-join", src):
        problems.append(f"{rel}: '-cp (... -join ...)' can be an EMPTY argument, which Windows PowerShell 5.1 drops: use a fallback such as '.'")
print(f"ps1 lint: {len(glob.glob(os.path.join(ROOT, 'scripts', '*.ps1')))} files, {len(problems)} problem(s)  [static only; no script was executed]")
for p in problems: print("  PROBLEM", p)
sys.exit(1 if problems else 0)
