#!/usr/bin/env python3
# SPDX-License-Identifier: GPL-3.0-or-later
"""Build a self-contained Xfce session script with a source-only Python zipapp."""
import argparse
import base64
import hashlib
import io
from pathlib import Path
import subprocess
import zipfile

HERE = Path(__file__).resolve().parent
ANCHOR = b'export XAUTHORITY="$r/Xauthority"\n'
SOURCES = ("__main__", "bundle", "catalog", "cli", "explorer", "paint", "publish", "terminal", "view", "window",
           "history", "projects", "workspace", "deskview")


def command():
    out = io.BytesIO()
    out.write(b"#!/usr/bin/python3 -I\n")
    with zipfile.ZipFile(out, "w") as archive:
        for module in SOURCES:
            name = module + ".py"
            data = (HERE / "src" / name).read_bytes()
            compile(data, name, "exec")
            item = zipfile.ZipInfo(name, (2026, 1, 1, 0, 0, 0))
            item.create_system = 3
            item.external_attr = 0o100600 << 16
            archive.writestr(item, data, compress_type=zipfile.ZIP_DEFLATED, compresslevel=9)
    return out.getvalue()


def snippet():
    data = command()
    code = (HERE / "session.inc").read_bytes()
    if code.count(b"@PAYLOAD@") != 1 or code.count(b"@DIGEST@") != 1:
        raise ValueError("Invalid launcher template")
    return code.replace(b"@PAYLOAD@", base64.encodebytes(data).rstrip()).replace(
        b"@DIGEST@", hashlib.sha256(data).hexdigest().encode("ascii"))


def script():
    base = (HERE / "start-xfce.base").read_bytes()
    if base.count(ANCHOR) != 1 or b"BEGIN Penguin Archivos" in base:
        raise ValueError("Expected the original desktop launcher from build 34")
    data = base.replace(ANCHOR, snippet() + ANCHOR)
    subprocess.run(["/bin/bash", "--noprofile", "--norc", "-n"], input=data,
                   env={"LC_ALL": "C"}, check=True)
    return data


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--out", type=Path, required=True)
    args = parser.parse_args()
    with args.out.open("xb") as target:
        target.write(script())
