"""Install a checksummed Nova MDK alongside existing versions without executing it."""
import argparse
import hashlib
import io
import json
from pathlib import Path
import re
import tempfile
import zipfile


def install(archive, digest, destination):
    if not re.fullmatch("[0-9a-fA-F]{64}", digest):
        raise ValueError("Provide the trusted SHA-256 of the entire ZIP")
    if destination.exists() or destination.is_symlink():
        raise FileExistsError(f"Choose an unused directory: {destination}")
    if archive.stat().st_size > 128 * 1024**2:
        raise ValueError("Unexpected archive size")
    contents = archive.read_bytes()
    if hashlib.sha256(contents).hexdigest() != digest.lower():
        raise ValueError("Archive SHA-256 mismatch")
    with zipfile.ZipFile(io.BytesIO(contents)) as kit:
        names = kit.namelist()
        if len(set(s.casefold() for s in names)) != len(names) or sum(e.file_size for e in kit.infolist()) > 256 * 1024**2:
            raise ValueError("Duplicate entries or excessive expanded size")
        manifest = json.loads(kit.read("mdk.json"))
        if manifest["schema"] != 1 or manifest["java"] != 17:
            raise ValueError("Unsupported MDK format")
        entries = {item["path"]: item for item in manifest["files"]}
        if len(entries) != len(manifest["files"]) or set(names) != set(entries) | {"mdk.json"}:
            raise ValueError("Manifest and archive disagree")
        required = {"bin/nova", "bin/nova.cmd", "bin/nova.ps1", "LICENSE",
                    f"lib/nova-devtools-{manifest['version']}.jar"}
        if not required.issubset(entries):
            raise ValueError("Incomplete toolchain")
        destination.parent.mkdir(parents=True, exist_ok=True)
        with tempfile.TemporaryDirectory(dir=destination.parent) as temp:
            stage = Path(temp) / "kit"
            for name in names:
                if any(not re.fullmatch("[A-Za-z0-9_-][A-Za-z0-9_.-]*", part) or part.endswith(".")
                       for part in name.split("/")):
                    raise ValueError("Invalid archive path")
                data = kit.read(name)
                if name != "mdk.json":
                    entry = entries[name]
                    if len(data) != entry["size"] or hashlib.sha256(data).hexdigest() != entry["sha256"]:
                        raise ValueError(f"Damaged entry {name}")
                path = stage / name
                path.parent.mkdir(parents=True, exist_ok=True)
                with path.open("xb") as file:
                    file.write(data)
            (stage / "bin/nova").chmod(0o755)
            destination.mkdir()
            try:
                # The new directory belongs exclusively to this installation.
                for path in stage.iterdir():
                    path.rename(destination / path.name)
            except OSError as exc:
                raise OSError(f"Incomplete installation at {destination}. Do not use it.") from exc
    return manifest["version"]


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("archive", type=Path)
    parser.add_argument("destination", type=Path)
    parser.add_argument("--sha256", required=True)
    args = parser.parse_args()
    version = install(args.archive, args.sha256, args.destination)
    print(f"NOVA {version} installed. Add {args.destination.absolute() / 'bin'} to PATH.")
