"""Validate the live catalog and its separate illustrative fixture."""
import json
import re
from pathlib import Path
from urllib.parse import urlsplit

ROOT = Path(__file__).resolve().parents[1]
ID = r"[a-z][a-z0-9_]{1,63}"
VERSION = r"[0-9]+\.[0-9]+\.[0-9]+"

def require(condition, name):
    if not condition:
        raise ValueError(f"Invalid catalog field: {name}")

def matches(value, pattern):
    return isinstance(value, str) and re.fullmatch(pattern, value) is not None

def https(value, fixture):
    if not isinstance(value, str):
        return False
    url = urlsplit(value)
    return (url.scheme == "https" and bool(url.hostname) and not url.username and
            not url.password and (fixture or not url.hostname.endswith(".invalid")))

def validate(file, fixture=False):
    index = json.loads(file.read_text(encoding="utf-8"))
    require(type(index["schemaVersion"]) is int and index["schemaVersion"] == 1, "schemaVersion")
    require(isinstance(index["mods"], list), "mods")
    ids = set()
    for mod in index["mods"]:
        require(matches(mod["id"], ID) and mod["id"] not in ids, "id")
        ids.add(mod["id"])
        for key in ("name", "description", "author", "license"):
            require(isinstance(mod[key], str) and mod[key].strip(), key)
        for key in ("projectUrl", "icon"):
            require(https(mod[key], fixture), key)
        require(isinstance(mod["screenshots"], list) and
                all(https(url, fixture) for url in mod["screenshots"]), "screenshots")
        require(mod["status"] in ("experimental", "active", "archived"), "status")
        require(isinstance(mod["versions"], list) and mod["versions"], "versions")
        seen = set()
        for version in mod["versions"]:
            number = version["version"]
            require(matches(number, VERSION) and number not in seen, "version")
            seen.add(number)
            for key in ("minecraftVersions", "novaVersions"):
                require(isinstance(version[key], list) and version[key] and
                        all(isinstance(target, str) and target.strip() for target in version[key]), key)
            for key in ("client", "server"):
                require(version[key] in ("supported", "unsupported", "untested"), key)
            require(https(version["downloadUrl"], fixture), "downloadUrl")
            require(matches(version["sha256"], r"[0-9a-f]{64}") and
                    (fixture or version["sha256"] != "0" * 64), "sha256")
            require(isinstance(version["dependencies"], list), "dependencies")
            for dependency in version["dependencies"]:
                require(matches(dependency["id"], ID) and
                        matches(dependency["range"], r"(?:\*|(?:>=|\^)?" + VERSION + ")"), "dependencies")
    print(f"{file.relative_to(ROOT)}: {len(ids)} record(s) verified")

validate(ROOT / "mods/mod-index.json")
validate(ROOT / "mods/examples/sample-index.json", fixture=True)
