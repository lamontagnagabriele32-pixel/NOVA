"""Drive the native eframe application through its real workspace actions."""
from pathlib import Path
import hashlib
import json
import os
import subprocess
import tempfile
import zipfile

ROOT = Path(__file__).resolve().parents[1]
version = json.loads((ROOT / "website/cli-reference.json").read_text())["loaderVersion"]
archive = ROOT / f"build/mdk/nova-mdk-{version}.zip"
binary = ROOT / "nova-studio-rust/target/debug" / ("nova-studio.exe" if os.name == "nt" else "nova-studio")
if hashlib.sha256(archive.read_bytes()).hexdigest() != archive.with_suffix(".zip.sha256").read_text().split()[0]:
    raise RuntimeError("MDK checksum mismatch")

with tempfile.TemporaryDirectory(prefix="nova studio verification ") as sandbox:
    base = Path(sandbox)
    kit = base / "kit"
    with zipfile.ZipFile(archive) as packed:
        packed.extractall(kit)
    env = dict(os.environ, NOVA_HOME=str(kit))
    run = subprocess.run([binary, "--verify-workspace"], cwd=base, env=env, text=True,
                         errors="replace", capture_output=True, timeout=300)
    print(run.stdout)
    print(run.stderr)
    run.check_returncode()
    if "STUDIO WORKSPACE VERIFIED" not in run.stdout:
        raise RuntimeError("Studio did not complete verification")
    mod = base / "StudioMod"
    if "Studio saved this edit!" not in (mod / "src/main.nova").read_text():
        raise RuntimeError("File edit was not saved")
    with zipfile.ZipFile(next((mod / "build/nova/artifacts").glob("*-source.zip"))) as built:
        if b"Studio saved this edit!" not in built.read("src/main.nova"):
            raise RuntimeError("Artifact did not contain edited source")
    if (mod / ".nova/session.properties").exists():
        raise RuntimeError("DevHost session leaked")
    print("PASS native Studio, CLI, LSP, DAP, archive and game startup")
