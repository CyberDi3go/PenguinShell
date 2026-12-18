#!/usr/bin/env python3
# SPDX-License-Identifier: GPL-3.0-or-later
"""Verify signed build 36 against build 34 and optionally 35, then test in a disposable HOME."""
import argparse
import hashlib
import json
import os
from pathlib import Path
import re
import stat
import subprocess
import tempfile
import zipfile

import assemble
import integrate


def check(ok, message):
    if not ok:
        raise ValueError(message)


def compare_entries(source, apk, version):
    """Compare every payload independently of signing blocks and alignment padding."""
    with zipfile.ZipFile(source) as old, zipfile.ZipFile(apk) as new:
        check(old.namelist() == new.namelist() and len(old.namelist()) == 153, "Archive layout")
        for name in old.namelist():
            check(old.getinfo(name).compress_type == new.getinfo(name).compress_type, "Compression changed")
            if name in (assemble.MANIFEST, assemble.START):
                continue
            with old.open(name) as a, new.open(name) as b:
                check(hashlib.file_digest(a, "sha256").digest() == hashlib.file_digest(b, "sha256").digest(),
                      "Unrelated APK entry changed: " + name)
        expected = assemble.manifest36(old.read(assemble.MANIFEST), from_version=version)
        check(expected == new.read(assemble.MANIFEST), "Unexpected manifest")
        previous_script = old.read(assemble.START)
        if version == 34:
            check(previous_script == (integrate.HERE / "start-xfce.base").read_bytes(), "Unexpected original")
        script = new.read(assemble.START)
        check(script != previous_script, "Missing desktop changes")
        return script


def fingerprint(path):
    """Track unexpected replacement or metadata writes as well as payload changes."""
    info = path.lstat()
    check(stat.S_ISREG(info.st_mode) and info.st_nlink == 1, "Expected independent file")
    return (info.st_dev, info.st_ino, info.st_mode, info.st_mtime_ns, info.st_ctime_ns, assemble.sha(path))


def check_workspace(home, run):
    project = "Órbita 36"
    created = run("proyecto", project)
    check(created["ruta"] == project and created["documento"] == project + "/README.md", "Project paths")
    folder = home / project
    for subdir in (folder, folder / "Documentos", folder / "Recursos", folder / "Entregas"):
        check(stat.S_ISDIR(subdir.lstat().st_mode) and subdir.stat().st_mode & 0o077 == 0, "Private project")
    readme = folder / "README.md"
    check(project in readme.read_text(encoding="utf-8"), "Initial project document")
    originals = {readme: fingerprint(readme)}
    run("proyecto", project, status=1)
    check(run("proyectos")["total"] == 0, "Unexpected automatic pin")
    check(run("fijar", project)["fijada"] is True, "Pin project")
    check(run("proyectos")["resultados"] == [{"ruta": project}], "Persisted project pin")
    for kind, title, section in (("tareas", "Plan", "## Por hacer"), ("nota", "Reunión", "## Ideas"),
                                 ("informe", "Pruebas", "## Resultados"), ("texto", "Anexo", "")):
        base = f"{project}/Documentos/{title}"
        path = base + (".txt" if kind == "texto" else ".md")
        record = run("nuevo", kind, base)
        document = home / path
        text = document.read_text(encoding="utf-8")
        check(record["ruta"] == path and record["tipo"] == kind and record["bytes"] == len(text.encode()),
              "Template metadata")
        check((title in text and section in text) if section else not text, "Template content")
        check(document.stat().st_mode & 0o077 == 0, "Private document")
        originals[document] = fingerprint(document)
        run("nuevo", kind, path, status=1)
        check(fingerprint(document) == originals[document], "Document collision overwrote original")

    relative = project + "/Documentos/Plan.md"
    current = home / relative
    old = current.read_bytes()
    first = run("guardar", relative)
    token = first["id"]
    check(re.fullmatch("[0-9a-f]{16}", token) and first["ruta"] == relative and first["bytes"] == len(old)
          and first["sha256"] == hashlib.sha256(old).hexdigest(), "Revision metadata")
    check(fingerprint(current) == originals[current], "Saving changed the document")
    # Simulate one explicit edit in this disposable HOME, then protect the new original.
    current.write_bytes(old + b"Pendiente de validar\n")
    originals[current] = fingerprint(current)
    second = run("guardar", relative)
    check(second["id"] != token and second["sha256"] == assemble.sha(current), "Second revision")
    revisions = run("versiones", relative)
    check(revisions["total"] == 2 and [row["id"] for row in revisions["resultados"]] == [second["id"], token],
          "Revision order")
    page = run("versiones", relative, "-n", "1", "--pagina", "2")
    check(page["paginas"] == 2 and page["pagina"] == 2 and page["resultados"] == revisions["resultados"][1:],
          "Revision pagination")
    check(run("versiones", created["documento"])["total"] == 0, "Revision path filter")
    check("+Pendiente de validar" in run("cambios", token)["diferencias"], "Revision diff")
    verified = run("verificar", token)
    check(verified["verificada"] is True and verified["sha256"] == first["sha256"], "Saved checksum")

    for _ in range(2):
        result = run("recuperar", token)
        restored = home / result["ruta"]
        check(result["id"] == token and restored.parent == home and restored not in originals,
              "Restore must create a separate copy")
        check(restored.read_bytes() == old and restored.stat().st_mode & 0o077 == 0, "Restored data and mode")
        originals[restored] = fingerprint(restored)

    # Flip a payload byte in the second synthetic revision. No partial copy may appear.
    store = home / ".local/share/penguin-archivos/historial-v1"
    check(re.fullmatch("[0-9a-f]{16}", second["id"]), "Revision ID")
    damaged = store / (second["id"] + ".rev")
    check(fingerprint(damaged)[2] & 0o077 == 0, "Private history")
    with damaged.open("r+b") as output:
        output.seek(-1, os.SEEK_END)
        byte = output.read(1)[0]
        output.seek(-1, os.SEEK_END)
        output.write(bytes([byte ^ 1]))
    paths = set(home.rglob("*"))
    for action in ("verificar", "recuperar", "cambios"):
        run(action, second["id"], status=1)
    check(set(home.rglob("*")) == paths, "Damaged revision left files behind")
    check(run("verificar", token) == verified, "A damaged revision affected another version")
    check(run("fijar", project)["fijada"] is False and run("proyectos")["total"] == 0, "Unpin project")
    check(all(fingerprint(path) == before for path, before in originals.items()), "Original was changed")
    print("JSON projects, pins, four templates, history, diff, restore collision and damaged copy checks passed.")


def verify(base, apk, previous=None):
    tools = Path(os.environ["ANDROID_HOME"]) / "build-tools/36.0.0"
    check(assemble.sha(base) == assemble.BASE_HASH, "Wrong base version")
    sources = [(base, 34)]
    if previous is not None:
        check(assemble.sha(previous) == assemble.PREVIOUS_HASH, "Wrong previous APK SHA-256 (expected build 35)")
        sources.append((previous, 35))
    assemble.verify_signature(tools, apk)
    assemble.run(tools/"zipalign", "-c", "-P", "16", "4", apk)
    expected = integrate.script()
    for source, version in sources:
        assemble.verify_signature(tools, source)
        assemble.verify_metadata(tools, source, apk, version)
        script = compare_entries(source, apk, version)
        check(script == expected, "Not built from these sources or different compression")
        print(f"{version} -> 36: 151 unchanged entries, versionCode and launcher only, same certificate and package.")
    fragment = script[script.index(b"# BEGIN Penguin Archivos"):script.index(integrate.ANCHOR)]
    check(fragment == integrate.snippet(), "Launcher check failed")
    exercise_session(fragment)
    print("APK SHA-256", assemble.sha(apk))


def exercise_session(fragment):
    """Run only the launcher fragment extracted from the verified package."""
    with tempfile.TemporaryDirectory() as tmp:
        tmp = Path(tmp)
        runtime, home = tmp / "r.abc123", tmp / "home"
        home.mkdir()
        (runtime / "bin").mkdir(parents=True)
        env = dict(HOME=str(home), PATH="/usr/bin:/bin", LANG="C.UTF-8")
        subprocess.run(["/bin/bash", "--noprofile", "--norc", "-s", "--", str(runtime)],
            input=b'set -euo pipefail\numask 077\nr=$1\n' + fragment + b'test -n "$XDG_DATA_DIRS"\n',
            env=env, check=True, cwd=home)
        cmd = runtime / "bin/ps-archivos"
        check(cmd.read_bytes() == integrate.command(), "Corrupt embedded command")
        def run(command, *args, status=0):
            process = subprocess.run([cmd, "--json", command, *args], env=env, cwd=home,
                                     capture_output=True, timeout=120)
            check(process.returncode == status, f"{command} returned {process.returncode}, expected {status}")
            check(not (process.stdout if status else process.stderr), f"Unexpected output for {command}")
            data = json.loads(process.stderr if status else process.stdout)
            check(isinstance(data, dict), f"Expected JSON object for {command}")
            if status:
                check(data.get("codigo") == status and data.get("error"), f"Invalid error for {command}")
            else:
                check(data.get("comando") == command, f"Invalid command in JSON for {command}")
            return data

        (home/".privado").write_text("never include")
        (home/"notas").write_text("SALA 1\npendiente\n")
        (home/"copia").write_bytes((home/"notas").read_bytes())
        (home/"notas-v2").write_text("SALA 1\nterminado\n")
        originals = {path: fingerprint(path) for path in home.iterdir() if path.is_file()}
        check(run("recientes")["total"] == 3, "Hidden file")
        check(run("texto","pendiente")["total"] == 2, "Text query")
        check(run("duplicados")["total"] == 2, "Duplicate query")
        check("+terminado" in run("diferencias","notas","notas-v2")["diferencias"], "Comparison")
        check_workspace(home, run)
        with (home/"muestra.bin").open("xb") as file:
            for _ in range(64):
                file.write(os.urandom(1024*1024))
        digest = assemble.sha(home/"muestra.bin")
        check(run("sha256","muestra.bin")["sha256"] == digest, "Checksum")
        dest = home / run("zip","notas","muestra.bin")["ruta"]
        check(dest.is_file() and not dest.is_symlink() and dest.stat().st_nlink == 1, "Non-regular result")
        with zipfile.ZipFile(dest) as bundle:
            check(bundle.namelist() == ["notas","muestra.bin"], "Selection")
            check(bundle.read("notas") == (home/"notas").read_bytes(), "Text bytes")
            with bundle.open("muestra.bin") as out:
                check(hashlib.file_digest(out,"sha256").hexdigest() == digest, "Binary bytes")
        check(assemble.sha(home/"muestra.bin") == digest, "Unexpected change to original")
        check(all(fingerprint(path) == before for path, before in originals.items()), "Fixture changed")
        print("Embedded command. Text, duplicates, comparison, digest and 64 MiB roundtrip passed.")


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--base", type=Path, required=True)
    parser.add_argument("--apk", type=Path, required=True)
    parser.add_argument("--previous", type=Path, help="Also compare to the pinned signed build 35")
    args = parser.parse_args()
    verify(args.base, args.apk, args.previous)
