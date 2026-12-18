"""Build and verify a deterministic, source-only example ZIP and local build JARs."""
from hashlib import sha256
from io import BytesIO
from pathlib import Path
from zipfile import ZipFile, ZipInfo

ROOT = Path(__file__).resolve().parents[1]
OUTPUT = ROOT / "build/public-launch"
ARCHIVE = "nova-examples-0.1.0-dev.1-source.zip"
EXAMPLES = ("hello-world", "content-example", "advanced-example", "08-dependencies/core-lib")
MODULES = ("nova-protocol", "nova-api", "nova-compiler", "nova-runtime",
           "nova-adapter", "nova-launcher", "nova-devtools")

def require(condition, message):
    if not condition:
        raise ValueError(message)

sources = {name: name for name in ["LICENSE", *(f"examples/{example}/{name}" for example in EXAMPLES
           for name in ("nova.mod.json", "src/main.nova"))]}
sources["README.md"] = "PUBLIC_LAUNCH/RELEASE_PREPARATION/EXAMPLE_ARCHIVE_README.md"
paths = sorted(sources)
def source_archive():
    output = BytesIO()
    with ZipFile(output, "w") as archive:
        for name in paths:
            item = ZipInfo(name, (1980, 1, 1, 0, 0, 0))
            item.create_system = 3
            item.external_attr = 0o100644 << 16
            data = (ROOT / sources[name]).read_bytes().replace(b"\r\n", b"\n")
            archive.writestr(item, data)
    return output.getvalue()

artifacts = [ROOT / "build/jars" / f"{name}.jar" for name in MODULES]
for jar in artifacts:
    with ZipFile(jar) as archive:
        require(archive.testzip() is None, f"Invalid JAR: {jar.name}")
        require(any(name.endswith(".class") for name in archive.namelist()), f"No classes: {jar.name}")
        if jar.name == "nova-adapter.jar":
            require(b"Premain-Class: dev.nova.adapter.agent.NovaAgent" in
                    archive.read("META-INF/MANIFEST.MF"), "Missing agent manifest")
data = source_archive()
require(data == source_archive(), "Example ZIP is not reproducible")
with ZipFile(BytesIO(data)) as archive:
    require(archive.namelist() == paths and archive.testzip() is None, "Invalid source archive")
OUTPUT.mkdir(parents=True, exist_ok=True)
zip_path = OUTPUT / ARCHIVE
zip_path.write_bytes(data)
artifacts.append(zip_path)
checksum = "".join(f"{sha256(file.read_bytes()).hexdigest()}  {file.relative_to(ROOT).as_posix()}\n"
                   for file in artifacts)
(OUTPUT / "SHA256SUMS.txt").write_text(checksum, encoding="ascii", newline="\n")
print(f"Verified {len(MODULES)} module JARs and created {zip_path.relative_to(ROOT)}")
print("Wrote build/public-launch/SHA256SUMS.txt")
