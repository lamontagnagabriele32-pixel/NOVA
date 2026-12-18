"""Exercise the local installer without running any installed software."""
import hashlib
from pathlib import Path
import runpy
import tempfile

root = Path(__file__).resolve().parents[1]
install = runpy.run_path(str(root / "scripts/install-mdk.py"))["install"]
archive = root / "build/mdk/nova-mdk-0.1.0.zip"
digest = archive.with_suffix(".zip.sha256").read_text().split()[0]
with tempfile.TemporaryDirectory(prefix="nova install ") as temp:
    destination = Path(temp) / "kit"
    try:
        install(archive, "0" * 64, destination)
        raise AssertionError("Tampered package accepted")
    except ValueError:
        assert not destination.exists()
    assert install(archive, digest, destination) == "0.1.0"
    script = destination / "bin/nova"
    original = hashlib.sha256(script.read_bytes()).digest()
    try:
        install(archive, digest, destination)
        raise AssertionError("Existing installation overwritten")
    except FileExistsError:
        assert hashlib.sha256(script.read_bytes()).digest() == original
print("PASS checksum rejection, clean installation and existing destination protection")
