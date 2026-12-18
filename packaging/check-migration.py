#!/usr/bin/env python3
# SPDX-License-Identifier: GPL-3.0-or-later
"""Simulate an interrupted update using selected package data from Penguin Shell 2.0.

This exercises R6MigrationTest with a *new* fixture, not the original R5 rootfs.
It does not boot the image, install packages or require elevated privileges.
"""
import argparse
import hashlib
import io
import os
from pathlib import Path
import stat
import subprocess
import tarfile
import tempfile


IMAGE = "9b22902b0e29ab9d6ca1d749fce38344650e53bca1693c01a6458a5f3b7ccd40"
STATUS = "var/lib/dpkg/status"
CONFIG = "var/cache/debconf/config.dat"
FILES = (STATUS, CONFIG, "etc/debian_version", "etc/dpkg/dpkg.cfg",
         "var/lib/dpkg/available", "var/lib/dpkg/info/dpkg.list",
         "var/lib/dpkg/info/dpkg.md5sums", "var/cache/debconf/templates.dat")
# All links are new, relative, single-component names in the same directory.
LINKS = {
    STATUS: ".l2s.status0001", STATUS + "-old": ".l2s.status0001",
    "var/lib/dpkg/.l2s.status0001": ".l2s.status0001.0002",
    "etc/group.lock": ".l2s.group.120001", "etc/group.12": ".l2s.group.120001",
    "etc/.l2s.group.120001": ".l2s.group.120001.0002",
}


def require(condition, message):
    if not condition:
        raise RuntimeError(message)


def read_image(path):
    data = {}
    with path.open("rb") as source:
        total = hashlib.sha256()
        for block in iter(lambda: source.read(1 << 20), b""):
            total.update(block)
        require(total.hexdigest() == IMAGE, "Unexpected Debian image")
        source.seek(0)
        with tarfile.open(fileobj=source, mode="r|gz") as image:
            for item in image:
                name = item.name.removeprefix("./")
                if name in FILES:
                    require(name not in data and item.isfile() and 0 < item.size <= 2 << 20,
                            "Invalid package data for " + name)
                    data[name] = image.extractfile(item).read()
    require(set(data) == set(FILES), "Incomplete Debian fixture")
    packages = [line for line in data[STATUS].splitlines() if line.startswith(b"Package: ")]
    require(len(packages) == 394 and packages.count(b"Package: dpkg") == 1, "Unexpected dpkg inventory")
    require(b"Name: debconf/frontend\nTemplate: debconf/frontend\nValue: Dialog\n" in data[CONFIG],
            "Expected the original Dialog setting")
    return data


def make_tar(path, data):
    # Rebuild a deterministic TAR. No directories, paths, links, modes or
    # ownership metadata from the source image are extracted to the host.
    with tarfile.open(path, "x", format=tarfile.USTAR_FORMAT) as archive:
        for name in FILES:
            item = tarfile.TarInfo(name + "-new" if name == STATUS else name)
            item.mode = 0o644
            item.size = len(data[name])
            archive.addfile(item, io.BytesIO(data[name]))
        for name, target in LINKS.items():
            require(Path(target).name == target and target.startswith(".l2s."), "Invalid local link")
            item = tarfile.TarInfo(name)
            item.type = tarfile.SYMTYPE
            item.linkname = target
            archive.addfile(item)


def read_regular(root, name):
    current = root
    for component in Path(name).parts[:-1]:
        current /= component
        require(stat.S_ISDIR(current.lstat().st_mode), "Expected directory in " + name)
    require(stat.S_ISREG((root / name).lstat().st_mode), "Expected regular file at " + name)
    return (root / name).read_bytes()


def verify(root, data, migrated):
    # Also fails if Gradle skipped the test or replayed a cached result.
    for name in FILES:
        actual = read_regular(root, name)
        if name == CONFIG and migrated:
            require(b"Name: debconf/frontend\nTemplate: debconf/frontend\nValue: Teletype\n" in actual,
                    "Debconf migration missing")
        else:
            require(actual == data[name], "Content changed at " + name)
    require(read_regular(root, STATUS + "-old") == data[STATUS], "Backup differs from original status")
    for name in [STATUS + "-new", *LINKS]:
        if name in (STATUS, STATUS + "-old"):
            continue
        require(not os.path.lexists(root / name), "Leftover file at " + name)
    if migrated:
        require(read_regular(root, "etc/hostname") == b"pixel\n", "Hostname migration missing")


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--image", type=Path, required=True)
    parser.add_argument("--smoke", type=Path, metavar="SHELL_REFERENCE")
    parser.add_argument("command", nargs=argparse.REMAINDER)
    args = parser.parse_args()
    command = args.command[1:] if args.command[:1] == ["--"] else args.command
    if bool(command) == bool(args.smoke):
        parser.error("Use either --smoke native/tests/l2s-repair.sh or -- ./gradlew ...")
    data = read_image(args.image)
    with tempfile.TemporaryDirectory(prefix="penguin-migration-") as temp:
        root = Path(temp).resolve() / "rootfs"
        (root / "usr").mkdir(parents=True)
        archive = root.parent / "interrupted.tar"
        make_tar(archive, data)
        print("SIMULATION Debian 13, 394 packages, interrupted update, fixture SHA-256",
              hashlib.sha256(archive.read_bytes()).hexdigest(), flush=True)
        if args.smoke:
            subprocess.run(["tar", "-xpf", archive, "-C", root], check=True)
            require((root / STATUS).is_symlink() and not (root / STATUS).exists(), "Missing interruption")
            for phase in ("rootfs reparado", "nada que reparar"):
                result = subprocess.run(["sh", args.smoke, root], check=True, capture_output=True,
                                        timeout=60, text=True)
                require(result.stdout.strip() == "l2s-repair: " + phase, "Unexpected repair phase")
                verify(root, data, migrated=False)
            print("PASS simulated fixture, shell reference only, two passes")
        else:
            env = dict(os.environ, TL_L2S_ROOTFS=str(root), TL_L2S_DAMAGED=str(archive), TL_L2S_KEEP="1")
            subprocess.run(command, check=True, env=env)
            verify(root, data, migrated=True)
            print("PASS simulated migration, 394 packages preserved, debconf updated")


if __name__ == "__main__":
    main()
