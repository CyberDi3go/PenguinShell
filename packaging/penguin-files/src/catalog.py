# SPDX-License-Identifier: GPL-3.0-or-later
"""Read-only, bounded searches in the visible part of a Debian home directory."""
from __future__ import annotations

import errno
import hashlib
import os
import stat
import unicodedata as ud
from collections import defaultdict
from collections.abc import Callable, Iterable, Iterator
from contextlib import contextmanager
from dataclasses import dataclass
from functools import cached_property
from typing import BinaryIO

Cancel = Callable[[], bool]
MAX_FILES = 12_000
MAX_DEPTH = 32
MAX_VISITS = 48_000
MAX_PATH_BYTES = 4 << 20
TEXT_FILE = 2 << 20
TEXT_TOTAL = 64 << 20
TEXT_RESULTS = 300
SNIPPET = 160
DUPLICATE_TOTAL = 1 << 30
_CHUNK = 128 << 10
_LINE = 65_536
_DIR = os.O_RDONLY | os.O_DIRECTORY | os.O_CLOEXEC | os.O_NOFOLLOW
_FILE = os.O_RDONLY | os.O_NONBLOCK | os.O_CLOEXEC | os.O_NOFOLLOW
_UNSAFE = frozenset(("Cc", "Cf", "Cs", "Zl", "Zp"))


def _fold(text: str) -> str:
    folded = text.casefold()
    if folded.isascii():
        return folded
    return "".join(c for c in ud.normalize("NFD", folded) if ud.category(c) != "Mn")


@dataclass(frozen=True)
class Entry:
    path: str
    size: int
    mtime_ns: int
    dev: int
    ino: int
    ctime_ns: int | None = None

    @cached_property
    def _path_key(self) -> str:
        # Entries constructed outside scan() can also participate in search.
        return _fold(self.path)


def _check(cancel: Cancel) -> None:
    if cancel():
        raise InterruptedError(errno.EINTR, "Operación cancelada")


def _visible(name: str) -> bool:
    if not name or name[0] == "." or name != name.strip():
        return False
    if name.isascii():
        return name.isprintable() and "/" not in name and "\\" not in name and ":" not in name
    return not any(c in "/\\:\ufffd" or ud.category(c) in _UNSAFE for c in name)


@contextmanager
def _directory(home: str, parts: Iterable[str] = ()) -> Iterator[int]:
    """Anchor every lookup, including home itself, to an open directory."""
    path = os.fspath(home)
    if not isinstance(path, str) or not path.startswith("/") or "\0" in path:
        raise OSError(errno.EINVAL, "Carpeta personal inválida")
    roots = [p for p in path.split("/") if p]
    if not roots or any(p in (".", "..") for p in roots):
        raise OSError(errno.EINVAL, "Carpeta personal inválida")
    fd = os.open("/", _DIR)
    try:
        for component in (*roots, *parts):
            newfd = os.open(component, _DIR, dir_fd=fd)
            os.close(fd)
            fd = newfd
        yield fd
    finally:
        os.close(fd)


def _entry(name: str, info: os.stat_result) -> Entry:
    return Entry(name, info.st_size, info.st_mtime_ns, info.st_dev, info.st_ino, info.st_ctime_ns)


def _matches(entry: Entry, info: os.stat_result) -> None:
    # ctime also catches in-place changes followed by a restored mtime.
    if (not stat.S_ISREG(info.st_mode)
            or entry.dev != info.st_dev or entry.ino != info.st_ino
            or entry.size != info.st_size or entry.mtime_ns != info.st_mtime_ns
            or (entry.ctime_ns is not None and entry.ctime_ns != info.st_ctime_ns)):
        raise OSError(errno.ESTALE, "El archivo ha cambiado")


def _parts(path: str) -> list[str]:
    parts = path.split("/")
    if len(parts) > MAX_DEPTH + 1 or not all(_visible(p) for p in parts):
        raise OSError(errno.EINVAL, "Ruta de archivo no permitida")
    return parts


def resolve(home: str, path: str) -> Entry:
    """Look up one relative file without scanning the home directory."""
    parts = _parts(path)
    with _directory(home, parts[:-1]) as folder:
        info = os.stat(parts[-1], dir_fd=folder, follow_symlinks=False)
        if not stat.S_ISREG(info.st_mode):
            raise OSError(errno.EINVAL, "Elige un archivo normal")
        return _entry(path, info)


@contextmanager
def open_entry(home: str, entry: Entry) -> Iterator[BinaryIO]:
    """Open one regular file, detecting replacements before and during use.

    The caller must wait for context exit before publishing derived results.
    The post-read lookup also catches a replaced parent or a renamed file.
    """
    parts = _parts(entry.path)
    name = parts[-1]
    with _directory(home, parts[:-1]) as folder:
        _matches(entry, os.stat(name, dir_fd=folder, follow_symlinks=False))
        stream = os.fdopen(os.open(name, _FILE, dir_fd=folder), "rb")
    with stream:
        fd = stream.fileno()
        first = os.fstat(fd)
        _matches(entry, first)
        yield stream
        after = os.fstat(fd)
        _matches(entry, after)
        if first.st_ctime_ns != after.st_ctime_ns:
            raise OSError(errno.ESTALE, "El archivo ha cambiado")
        with _directory(home, parts[:-1]) as folder:
            _matches(entry, os.stat(name, dir_fd=folder, follow_symlinks=False))


def scan(home: str, cancel: Cancel, *, folders: list[str] | None = None) -> tuple[list[Entry], bool]:
    """Most recently modified first. The flag indicates a limited or incomplete scan."""
    files: list[Entry] = []
    visited: set[tuple[int, int]] = set()
    partial = stopped = False
    visits = path_bytes = folder_bytes = 0

    def visit(fd: int, prefix: str, key_prefix: str, depth: int) -> None:
        nonlocal partial, stopped, visits, path_bytes, folder_bytes
        stamp = os.fstat(fd)
        token = (stamp.st_dev, stamp.st_ino)
        if token in visited:
            partial = True
            return
        visited.add(token)
        with os.scandir(fd) as entries:
            for item in entries:
                _check(cancel)
                visits += 1
                if visits > MAX_VISITS:
                    partial = stopped = True
                    return
                if not _visible(item.name):
                    continue
                path = prefix + item.name
                encoded_size = len(os.fsencode(path))
                if encoded_size > 4095:
                    partial = True
                    continue
                try:
                    info = item.stat(follow_symlinks=False)
                    if stat.S_ISREG(info.st_mode):
                        path_bytes += encoded_size
                        if len(files) >= MAX_FILES or path_bytes > MAX_PATH_BYTES:
                            partial = stopped = True
                            return
                        entry = _entry(path, info)
                        # Index during the bounded background scan. Reuse the
                        # folded directory prefix, retaining no global names.
                        key = key_prefix + _fold(item.name)
                        object.__setattr__(entry, "_path_key", path if path == key else key)
                        files.append(entry)
                    elif stat.S_ISDIR(info.st_mode):
                        if depth >= MAX_DEPTH:
                            partial = True
                            continue
                        sub = os.open(item.name, _DIR, dir_fd=fd)
                        try:
                            # Include empty project folders at no extra filesystem cost.
                            if folders is not None:
                                if len(folders) < 2048 and folder_bytes + encoded_size <= 1 << 20:
                                    folders.append(path)
                                    folder_bytes += encoded_size
                                else:
                                    partial = True
                            visit(sub, path + "/", key_prefix + _fold(item.name) + "/", depth + 1)
                        finally:
                            os.close(sub)
                        if stopped:
                            return
                except InterruptedError:
                    raise
                except OSError:
                    partial = True

    try:
        _check(cancel)
        with _directory(home) as fd:
            visit(fd, "", "", 0)
    finally:
        # Break the recursive closure's reference to this catalog, including
        # when cancelled. Dropping the list can now release its index at once.
        del visit
    _check(cancel)
    files.sort(key=lambda e: (-e.mtime_ns, e.path))
    return files, partial


def search(entries: Iterable[Entry], query: str) -> list[Entry]:
    """Find all requested words in any order along the relative path."""
    words = sorted(set(_fold(query).split()), key=len, reverse=True)
    if not words:
        return list(entries)
    # Start with the longest word, then narrow the results in catalog order.
    first = words[0]
    found = [item for item in entries if first in item._path_key]
    for word in words[1:]:
        if not found:
            break
        found = [item for item in found if word in item._path_key]
    return found


def _snippet(line: str, offset: int) -> str:
    start = max(0, min(len(line) - SNIPPET + 2, offset - 30))
    end = start + SNIPPET - 2
    safe = "".join(" " if ud.category(c) in _UNSAFE else c for c in line[start:end])
    return ("…" if start else "") + safe.strip() + ("…" if end < len(line) else "")


def _read(stream: BinaryIO, size: int, cancel: Cancel) -> Iterator[bytes]:
    while size > 0:
        _check(cancel)
        block = stream.read(min(size, _CHUNK))
        if not block:
            raise OSError(errno.ESTALE, "Lectura incompleta")
        size -= len(block)
        yield block
    _check(cancel)


def _blocks(text: str, cancel: Cancel) -> Iterator[str | None]:
    """Yield complete lines in bounded groups, or None for one overlong line."""
    if "\r" in text:
        text = text.replace("\r\n", "\n").replace("\r", "\n")
    start = 0
    while start < len(text):
        _check(cancel)
        end = start + _LINE
        if end >= len(text):
            yield text[start:]
            return
        # The line limit counts the translated newline, if present.
        stop = text.rfind("\n", start, end) + 1
        if stop:
            yield text[start:stop]
            start = stop
            continue
        while end < len(text):
            _check(cancel)
            stop = text.find("\n", end, end + _LINE) + 1
            if stop:
                break
            end += _LINE
        start = stop or len(text)
        yield None


def _hits(block: str, needle: str, cancel: Cancel) -> Iterator[tuple[int, str]]:
    """Zero-based line numbers. Skip runs of non-matching lines in native code."""
    if "\n" in needle:
        return
    # NFC and casefold preserve LF boundaries. Never join separate lines.
    source = ud.normalize("NFC", block)
    folded = source.casefold()
    hit = folded.find(needle)
    if hit < 0:
        return
    # Expansions (ß -> ss) shift both line boundaries and snippet offsets.
    originals = source.split("\n") if len(folded) != len(source) else None
    row = cursor = 0
    while hit >= 0:
        _check(cancel)
        row += folded.count("\n", cursor, hit)
        start = folded.rfind("\n", 0, hit) + 1
        end = folded.find("\n", hit)
        if end == -1:
            end = len(folded)
        offset = hit - start
        if originals is None:
            line = source[start:end]
        else:
            line = originals[row]
            if len(line) != end - start:
                length = 0
                for i, character in enumerate(line):
                    length += len(character.casefold())
                    if length > offset:
                        offset = i
                        break
        yield row, _snippet(line, offset)
        row += 1
        cursor = end + 1
        hit = folded.find(needle, cursor)


def find_text(home: str, entries: Iterable[Entry], query: str,
              cancel: Cancel) -> tuple[list[tuple[Entry, int, str]], bool]:
    """Search literal text in UTF-8 files. Return one excerpt per matching line."""
    found: list[tuple[Entry, int, str]] = []
    partial = False
    remaining = TEXT_TOTAL
    _check(cancel)
    needle = ud.normalize("NFC", query).casefold()
    if not needle.strip():
        return [], False
    for item in entries:
        _check(cancel)
        if not item.size:
            continue
        if item.size > min(TEXT_FILE, remaining):
            partial = True
            continue
        remaining -= item.size
        try:
            with open_entry(home, item) as stream:
                raw = b"".join(_read(stream, item.size, cancel))
            if b"\0" in raw:
                continue
            text = raw.decode("utf-8-sig")
            del raw
        except UnicodeDecodeError:
            continue
        except InterruptedError:
            raise
        except OSError:
            partial = True
            continue
        number = 1
        for block in _blocks(text, cancel):
            if block is None:
                partial = True
                number += 1
                continue
            for row, snippet in _hits(block, needle, cancel):
                if len(found) == TEXT_RESULTS:
                    return found, True
                found.append((item, number + row, snippet))
            number += block.count("\n")
        del text
    _check(cancel)
    return found, partial


def digest(home: str, entry: Entry, cancel: Cancel) -> str:
    _check(cancel)
    sha = hashlib.sha256()
    with open_entry(home, entry) as stream:
        for block in _read(stream, entry.size, cancel):
            sha.update(block)
    return sha.hexdigest()


def duplicates(home: str, entries: Iterable[Entry], cancel: Cancel) -> tuple[list[list[Entry]], bool]:
    """Hash only size collisions, once per inode. Never modify a candidate."""
    sizes: dict[int, list[Entry]] = defaultdict(list)
    ids: set[tuple[int, int]] = set()
    _check(cancel)
    for item in entries:
        _check(cancel)
        key = (item.dev, item.ino)
        if key not in ids:
            ids.add(key)
            sizes[item.size].append(item)
    groups = []
    remaining = DUPLICATE_TOTAL
    partial = False
    for size in sorted(sizes, reverse=True):
        candidates = sizes[size]
        if len(candidates) < 2:
            continue
        if size * 2 > remaining:
            partial = True
            continue
        hashes: dict[str, list[Entry]] = defaultdict(list)
        for item in candidates:
            _check(cancel)
            if size > remaining:
                partial = True
                break
            remaining -= size
            try:
                hashes[digest(home, item, cancel)].append(item)
            except InterruptedError:
                raise
            except OSError:
                partial = True
        groups.extend(group for group in hashes.values() if len(group) > 1)
    groups.sort(key=lambda g: (len(g) - 1) * g[0].size, reverse=True)
    _check(cancel)
    return groups, partial
