"""Build a standalone binary MDK from the staged Gradle CLI."""
import argparse
import hashlib
import json
import os
from pathlib import Path
import subprocess
import tempfile
import zipfile

ROOT = Path(__file__).resolve().parents[1]
MODULES = ("adapter", "api", "compiler", "devtools", "launcher", "protocol", "runtime")
LIBRARIES = ("asm-9.7.jar", "asm-analysis-9.7.jar", "asm-commons-9.7.jar",
             "asm-tree-9.7.jar", "asm-util-9.7.jar", "gson-2.10.1.jar")
EXAMPLES = ("hello-world", "content-example", "advanced-example", "08-dependencies/core-lib")

def digest(data):
    return hashlib.sha256(data).hexdigest()

def build():
    ref = json.loads((ROOT / "website/cli-reference.json").read_text(encoding="utf-8"))
    version = ref["loaderVersion"]
    if not all(piece.isascii() and piece.isdigit() for piece in version.split(".")) or len(version.split(".")) != 3:
        raise ValueError("Invalid loader version")
    files = {}

    def add(name, source, text=False):
        data = (ROOT / source).read_bytes()
        files[name] = data.replace(b"\r\n", b"\n") if text else data

    for jar in (*LIBRARIES, *(f"nova-{module}-{version}.jar" for module in MODULES)):
        add(f"lib/{jar}", f"build/cli/lib/{jar}")
        with zipfile.ZipFile(ROOT / "build/cli/lib" / jar) as component:
            if component.testzip() is not None:
                raise ValueError(f"Corrupt staged library: {jar}")
            if jar.startswith("nova-adapter-") and b"Premain-Class:" not in component.read("META-INF/MANIFEST.MF"):
                raise ValueError("Adapter lacks its agent entry point")
    for name in ("nova", "nova.cmd", "nova.ps1"):
        add(f"bin/{name}", f"scripts/{name}", text=True)
    for name in ("README.md", "THIRD_PARTY_NOTICES.md", "licenses/ASM.txt", "licenses/Gson.txt"):
        add(name, f"mdk/{name}", text=True)
    add("LICENSE", "LICENSE", text=True)
    add("docs/CLI.md", "NOVA_CLI_REFERENCE.md", text=True)
    files["docs/CLI.md"] = files["docs/CLI.md"].replace(b"(INSTALLATION.md)", b"(../README.md)")
    for project in EXAMPLES:
        for leaf in ("nova.mod.json", "src/main.nova"):
            name = f"examples/{project}/{leaf}"
            add(name, name, text=True)

    manifest = {"schema": 1, "version": version, "minecraft": ref["minecraft"], "java": 17,
                "files": [{"path": name, "sha256": digest(data), "size": len(data)}
                          for name, data in sorted(files.items())]}
    files["mdk.json"] = (json.dumps(manifest, indent=2) + "\n").encode()
    output = ROOT / "build/mdk" / f"nova-mdk-{version}.zip"
    output.parent.mkdir(parents=True, exist_ok=True)
    with tempfile.NamedTemporaryFile(dir=output.parent, suffix=".zip", delete=False) as temp:
        tmp = Path(temp.name)
    try:
        with zipfile.ZipFile(tmp, "w") as archive:
            for name, data in sorted(files.items()):
                info = zipfile.ZipInfo(name, date_time=(2000, 1, 1, 0, 0, 0))
                info.create_system = 3
                info.external_attr = (0o100755 if name == "bin/nova" else 0o100644) << 16
                archive.writestr(info, data, compress_type=zipfile.ZIP_DEFLATED, compresslevel=9)
        with zipfile.ZipFile(tmp) as archive:
            if archive.testzip() is not None or archive.namelist() != sorted(files):
                raise ValueError("Invalid MDK ZIP")
            for entry in manifest["files"]:
                if digest(archive.read(entry["path"])) != entry["sha256"]:
                    raise ValueError(f"Archive digest mismatch: {entry['path']}")
        tmp.replace(output)
    finally:
        tmp.unlink(missing_ok=True)
    sha = digest(output.read_bytes())
    output.with_suffix(".zip.sha256").write_text(f"{sha}  {output.name}\n", encoding="ascii")
    print(f"Built {output.relative_to(ROOT)} ({len(files)} entries, SHA-256 {sha})", flush=True)
    return output

def smoke(archive, minecraft):
    with tempfile.TemporaryDirectory(prefix="nova mdk smoke ") as directory:
        sandbox = Path(directory)
        kit = sandbox / "kit"
        with zipfile.ZipFile(archive) as packed:
            packed.extractall(kit)
        work = sandbox / "workspace"
        work.mkdir()
        env = os.environ.copy()
        env.pop("NOVA_HOME", None)

        def invoke(cwd, *args):
            if os.name == "nt":
                shell = os.environ.get("COMSPEC", "cmd.exe")
                payload = subprocess.list2cmdline([str(kit / "bin/nova.cmd"), *args])
                command = f'"{shell}" /d /s /c "{payload}"'
            else:
                command = ["bash", str(kit / "bin/nova"), *args]
            return subprocess.run(command, cwd=cwd, env=env, text=True,
                                  errors="replace", capture_output=True, timeout=135)

        def nova(cwd, *args, expected=""):
            run = invoke(cwd, *args)
            output = run.stdout + run.stderr
            if run.returncode or expected not in output:
                raise RuntimeError(f"nova {' '.join(args)} failed ({run.returncode}):\n{output}")
            print(f"PASS nova {' '.join(args)}", flush=True)
            return output

        nova(work, "doctor", "--verify-mdk", expected="MDK integrity OK")
        for name, template in (("ExampleMod", "hello-world"), ("AssetsMod", "resources"),
                               ("ConsumerMod", "dependency"), ("ContentMod", "content")):
            nova(work, "create", name, "--template", template, expected="Created")
            project = work / name
            deps = ("--mod", "deps/core") if template == "dependency" else ()
            if name == "ExampleMod":
                nova(project, "doctor", expected="OK: load order")
            nova(project, "validate", *deps, expected="OK: load order")
            nova(project, "build", "--release", *deps, expected="candidate-source.zip")
            nova(project, "test", *deps, expected="Loader initialization and teardown")
            if template == "resources":
                with zipfile.ZipFile(next((project / "build/nova/artifacts").glob("*.zip"))) as built:
                    json.loads(built.read("resources/assets/assetsmod/lang/en_us.json"))
        project = work / "ExampleMod"
        nova(project, "devHost", "--ticks", "3", expected="Hello from ExampleMod!")
        if (project / ".nova/session.properties").exists():
            raise ValueError("Development host session survived normal shutdown")
        if minecraft:
            nova(project, "install", "--offline", expected="install complete")
            output = nova(project, "runClient", "--offline", "--game-dir", str(sandbox / "game"), "--stop-on",
                          "Backend library", "--max-seconds", "90", expected="[nova-bootstrap] mod examplemod: LOADED")
            if not all(marker in output for marker in ("Hello from ExampleMod!", "Backend library", "(stopped by --stop-on)")):
                raise ValueError("Client did not reach all smoke-test milestones")
            print("PASS startup handler, render backend and requested process stop", flush=True)
        license_path = kit / "LICENSE"
        license_path.write_bytes(license_path.read_bytes() + b"\n")
        result = invoke(work, "doctor", "--verify-mdk")
        if result.returncode != 1 or "MDK file missing or changed: LICENSE" not in result.stderr:
            raise ValueError("MDK did not refuse a changed file")
        print("PASS changed file rejected", flush=True)

if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--smoke", action="store_true")
    parser.add_argument("--minecraft", action="store_true", help="Use a locally populated Minecraft cache.")
    args = parser.parse_args()
    archive = build()
    if args.smoke or args.minecraft:
        smoke(archive, args.minecraft)
