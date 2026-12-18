# SPDX-License-Identifier: GPL-3.0-or-later
"""Explicitly opt in to a standalone copy. Do not edit startup files or replace user commands."""
import hashlib
import os
import stat
import sys
from publish import publish
from catalog import _directory, _DIR, _FILE, _entry, _matches


# SHA-256 of integrate.command() from the unmodified build 35.
_PREVIOUS_SHA256 = "c5480e9b46a2e36aafb3ad1701f6542fdc6c14d8e50a7ec269bf32ce350e49b2"
_COMMAND = "ps-archivos"
_ALTERNATE = "ps-archivos-36"
_LIMIT = 1024 * 1024
_CONFLICT = "Ya existe otro archivo en esa ruta. Se conserva tu copia."


def _read(fd, name, info):
    """Read one bounded, unchanged regular file. Never follow a final link."""
    if not stat.S_ISREG(info.st_mode) or info.st_nlink != 1 or info.st_size > _LIMIT:
        raise ValueError(_CONFLICT)
    entry = _entry(name, info)
    with os.fdopen(os.open(name, _FILE, dir_fd=fd), "rb") as source:
        _matches(entry, os.fstat(source.fileno()))
        data = source.read(_LIMIT + 1)
        _matches(entry, os.fstat(source.fileno()))
    _matches(entry, os.stat(name, dir_fd=fd, follow_symlinks=False))
    if len(data) != info.st_size:
        raise ValueError(_CONFLICT)
    return data


def _destination(fd, current, cancel):
    for name in (_COMMAND, _ALTERNATE):
        if cancel():
            raise InterruptedError()
        try:
            info = os.stat(name, dir_fd=fd, follow_symlinks=False)
        except FileNotFoundError:
            return name, False
        if info.st_mode & (stat.S_ISUID | stat.S_ISGID | stat.S_IWGRP | stat.S_IWOTH):
            raise ValueError(_CONFLICT)
        data = _read(fd, name, info)
        if data == current and info.st_mode & stat.S_IXUSR:
            return name, True
        # Only a byte-for-byte match of the previous release permits a second path.
        if name != _COMMAND or hashlib.sha256(data).hexdigest() != _PREVIOUS_SHA256:
            raise ValueError(_CONFLICT)
    raise ValueError(_CONFLICT)


def install(home, cancel):
    with _directory(home) as folder:
        fd = os.dup(folder)
        try:
            for name in (".local", "bin"):
                if cancel():
                    raise InterruptedError()
                try:
                    os.mkdir(name, 0o700, dir_fd=fd)
                except FileExistsError:
                    pass
                child = os.open(name, _DIR, dir_fd=fd)
                os.close(fd)
                fd = child
            source = sys.argv[0]
            data = _read(None, source, os.stat(source, follow_symlinks=False))
            if not data.startswith(b"#!/usr/bin/python3 -I\nPK"):
                raise ValueError("No se reconoce la copia de la aplicación.")
            target, installed = _destination(fd, data, cancel)
            path = "~/.local/bin/" + target
            if installed:
                return path
            tmp = ".ps-" + os.urandom(12).hex()
            new = os.open(tmp, os.O_CREAT | os.O_EXCL | os.O_NOFOLLOW | os.O_RDWR, 0o700, dir_fd=fd)
            info = os.fstat(new)
            try:
                with os.fdopen(new, "w+b", closefd=False) as out:
                    out.write(data)
                    out.flush()
                    os.fsync(new)
                    out.seek(0)
                    if hashlib.sha256(out.read(_LIMIT + 1)).digest() != hashlib.sha256(data).digest():
                        raise OSError()
                if cancel():
                    raise InterruptedError()
                now = os.stat(tmp, dir_fd=fd, follow_symlinks=False)
                if not stat.S_ISREG(now.st_mode) or not os.path.samestat(info, now):
                    raise OSError()
                try:
                    publish(fd, tmp, target)
                except FileExistsError:
                    raise ValueError(_CONFLICT) from None
            finally:
                try:
                    if os.path.samestat(info, os.stat(tmp, dir_fd=fd, follow_symlinks=False)):
                        os.unlink(tmp, dir_fd=fd)
                except FileNotFoundError:
                    pass
                finally:
                    os.close(new)
        finally:
            os.close(fd)
    return path
