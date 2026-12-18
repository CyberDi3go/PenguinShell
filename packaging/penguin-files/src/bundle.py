# SPDX-License-Identifier: GPL-3.0-or-later
"""Bounded text tools and verified, private ZIP exports for Penguin Shell."""
from __future__ import annotations

import codecs
import difflib
import errno
import hashlib
import os
import secrets
import stat
import time
import unicodedata
import zipfile
import zlib
from contextlib import contextmanager
from typing import BinaryIO

from publish import publish
from catalog import TEXT_FILE, Cancel, Entry, _check, _directory, _read, _visible, open_entry

_PREVIEW = 64 << 10
_COMPARE = 256 << 10
_MAX_ITEMS = 4096
_RESERVE = 64 << 20
_UNSAFE = frozenset(("Cc", "Cf", "Cs", "Zl", "Zp"))


def _safe(text: str) -> str:
    """No terminal escapes or invisible direction changes, even in a diff."""
    return "".join(
        char.encode("unicode_escape").decode("ascii")
        if char == "\\" or unicodedata.category(char) in _UNSAFE else char
        for char in text
    )


def _text(home: str, entry: Entry, limit: int, cancel: Cancel) -> str:
    _check(cancel)
    with open_entry(home, entry) as stream:
        raw = b"".join(_read(stream, min(entry.size, limit), cancel))
    if b"\0" in raw:
        raise ValueError("Archivo binario. Elige un documento de texto UTF-8.")
    try:
        # A preview can end in the middle of a multibyte character.
        return codecs.getincrementaldecoder("utf-8")().decode(raw, final=entry.size <= limit)
    except UnicodeDecodeError:
        raise ValueError("El archivo contiene datos que no son texto UTF-8.") from None


def preview(home: str, entry: Entry, cancel: Cancel) -> str:
    """Return a short line-numbered preview. Never start an external viewer."""
    text = _text(home, entry, _PREVIEW, cancel)
    if not text:
        return "Archivo vacío."
    lines = text.removeprefix("\ufeff").replace("\r\n", "\n").replace("\r", "\n").split("\n", 600)
    if lines and not lines[-1]:
        lines.pop()
    result = []
    remaining = _PREVIEW
    for i, line in enumerate(lines[:600], 1):
        _check(cancel)
        shown = f"{i:4}  {_safe(line)}"
        result.append(shown[:remaining])
        remaining -= len(shown) + 1
        if remaining <= 0:
            break
    if entry.size > _PREVIEW or len(lines) > 600 or remaining < 0:
        result.append("… Vista previa parcial.")
    return "\n".join(result)


def context(home: str, entry: Entry, number: int, cancel: Cancel) -> tuple[str, int]:
    """Open a bounded window around a search hit, including deep matches in logs."""
    if not number or entry.size > TEXT_FILE:
        return preview(home, entry, cancel), 0
    import io
    from collections import deque
    source = _text(home, entry, TEXT_FILE, cancel).removeprefix("\ufeff")
    # Keep only neighbouring lines. Even a file with a million short lines
    # never turns into a million-element list. Display the real line numbers.
    before, after = deque(maxlen=32), []
    match = None
    clipped = False
    with io.StringIO(source, newline=None) as stream:
        for i, line in enumerate(stream, 1):
            if i % 128 == 0:
                _check(cancel)
            if i > number + 64:
                clipped = True
                break
            if i < number:
                before.append((i, line[:2048].removesuffix("\n"), len(line) > 2048))
            elif i == number:
                match = (i, line.removesuffix("\n"), False)
            else:
                after.append((i, line[:2048].removesuffix("\n"), len(line) > 2048))
    if match is None:
        raise OSError(errno.ESTALE, "No se encontró la línea")
    result = ["…"] if number > 33 else []
    selected = len(result) + len(before)
    for i, text, cut in (*before, match, *after):
        _check(cancel)
        result.append(f"{i:4}  {_safe(text)}" + ("…" if cut else ""))
    if clipped:
        result.append("…")
    return "\n".join(result), selected + 1


def _lines(text: str) -> list[str]:
    parts = text.split("\n", 2000)
    if len(parts) == 2001 and parts[-1]:
        raise ValueError("La comparación admite hasta 2000 líneas por archivo.")
    # Keep CR, BOM and the final LF as data. Split only on LF, never on control codes.
    return [s + "\n" for s in parts[:-1]] + ([parts[-1]] if parts[-1] else [])


def compare(home: str, first: Entry, second: Entry, cancel: Cancel) -> str:
    """Compare the exact UTF-8 contents, with strict bounds on the matching work."""
    _check(cancel)
    if max(first.size, second.size) > _COMPARE:
        raise ValueError("La comparación admite hasta 256 KiB por archivo.")
    a = _lines(_text(home, first, _COMPARE, cancel))
    b = _lines(_text(home, second, _COMPARE, cancel))
    return diff(a, b, first.path, second.path, cancel)


def diff(a: list[str], b: list[str], first_path: str, second_path: str, cancel: Cancel) -> str:
    """Render two bounded line lists from _lines(), escaping terminal controls."""
    _check(cancel)
    if a == b:
        return "Los dos textos son idénticos."
    result = []
    remaining = 96 << 10
    for line in difflib.unified_diff(a, b, first_path, second_path, n=3):
        _check(cancel)
        shown = _safe(line.removesuffix("\n"))
        if not line.endswith("\n"):
            shown += "\n\\ Sin salto de línea final"
        if len(shown) > 4096:
            shown = shown[:2030] + " … línea recortada … " + shown[-2030:]
        result.append(shown[:remaining])
        remaining -= len(shown) + 1
        if remaining <= 0 or len(result) >= 1200:
            result.append("… Comparación parcial. Se alcanzó el límite de salida.")
            break
    return "\n".join(result)


def _space(fd: int, needed: int) -> None:
    fs = os.fstatvfs(fd)
    if fs.f_bavail * fs.f_frsize < _RESERVE + needed:
        raise OSError(errno.ENOSPC, "Espacio insuficiente para el ZIP y la reserva de 64 MiB.")


def _selection(entries: list[Entry]) -> int:
    if not 1 <= len(entries) <= _MAX_ITEMS:
        raise ValueError("Elige entre 1 y 4096 archivos para el ZIP.")
    names = set()
    bytes_in_names = total = 0
    for item in entries:
        name = item.path
        if not all(_visible(part) for part in name.split("/")) or item.size < 0:
            raise ValueError("Nombre de archivo no válido para el ZIP.")
        length = len(name.encode("utf-8"))
        bytes_in_names += length
        if length > 4095 or bytes_in_names > 1 << 20:
            raise ValueError("Los nombres ocupan demasiado espacio. Reduce la selección.")
        key = unicodedata.normalize("NFC", name).casefold()
        if key in names:
            raise ValueError("Algunos nombres coinciden al ignorar mayúsculas. Revisa la selección.")
        names.add(key)
        total += item.size
    if any(name[:i] in names for name in names for i, c in enumerate(name) if c == "/"):
        raise ValueError("Al extraer el ZIP, una carpeta y un archivo compartirían nombre.")
    # Account for an incompressible stream plus local headers and central directory.
    return total + total // 100 + 2 * bytes_in_names + 256 * len(entries)


def _build(home: str, out: BinaryIO, entries: list[Entry], cancel: Cancel) -> os.stat_result:
    hashes = []
    until_check = 4 << 20
    # Only relative paths and selected bytes. No comments, history or host metadata.
    with zipfile.ZipFile(out, "w", compression=zipfile.ZIP_DEFLATED, compresslevel=1) as archive:
        for item in entries:
            _check(cancel)
            digest = hashlib.sha256()
            with open_entry(home, item) as source:
                with archive.open(item.path, "w", force_zip64=item.size >= (1 << 30)) as member:
                    for part in _read(source, item.size, cancel):
                        until_check -= len(part)
                        if until_check <= 0:
                            _space(out.fileno(), 1 << 20)
                            until_check = 4 << 20
                        digest.update(part)
                        member.write(part)
            hashes.append(digest.digest())
    out.flush()
    _space(out.fileno(), 0)
    os.fsync(out.fileno())
    written = os.fstat(out.fileno())
    _check(cancel)
    # Re-read every compressed member. ZipExtFile checks CRC at EOF. Also bind
    # each decoded member's name and SHA-256 to its selected source.
    with zipfile.ZipFile(out, "r") as archive:
        if len(archive.infolist()) != len(entries):
            raise zipfile.BadZipFile()
        for item, expected, info in zip(entries, hashes, archive.infolist()):
            _check(cancel)
            if info.filename != item.path or info.file_size != item.size:
                raise zipfile.BadZipFile()
            actual = hashlib.sha256()
            with archive.open(info) as member:
                for part in _read(member, item.size, cancel):
                    actual.update(part)
                if member.read(1) or actual.digest() != expected:
                    raise zipfile.BadZipFile()
    return written


def _same(folder: int, name: str, original: os.stat_result) -> bool:
    try:
        return os.path.samestat(os.stat(name, dir_fd=folder, follow_symlinks=False), original)
    except FileNotFoundError:
        return False


@contextmanager
def _temporary(folder: int):
    temp = ".penguin-" + secrets.token_hex(16) + ".part"
    flags = os.O_RDWR | os.O_CREAT | os.O_EXCL | os.O_NOFOLLOW | os.O_CLOEXEC
    fd = os.open(temp, flags, 0o600, dir_fd=folder)
    with os.fdopen(fd, "w+b") as out:
        original = os.fstat(fd)
        try:
            yield temp, out
        finally:
            # Keep the original descriptor alive through cleanup so its inode
            # cannot be reused for a different file while we are checking it.
            if _same(folder, temp, original):
                os.unlink(temp, dir_fd=folder)


def write_zip(home: str, entries: list[Entry], cancel: Cancel) -> str:
    """Return the new relative filename. A cancelled operation never replaces a file."""
    _check(cancel)
    entries = list(entries)
    needed = _selection(entries)
    with _directory(home) as folder:
        _space(folder, needed)
        with _temporary(folder) as (temp, out):
            try:
                written = _build(home, out, entries, cancel)
            except (zipfile.BadZipFile, zipfile.LargeZipFile, zlib.error):
                raise ValueError("No se pudo verificar el ZIP. Revisa la selección e inténtalo de nuevo.") from None
            stamp = time.strftime("Penguin-%Y%m%d-%H%M%S")
            for i in range(1, 1000):
                _check(cancel)
                name = stamp + ("" if i == 1 else f"-{i}") + ".zip"
                with _directory(home) as current:
                    if not os.path.samestat(os.fstat(current), os.fstat(folder)):
                        raise OSError(errno.ESTALE, "La carpeta personal ha cambiado.")
                now = os.fstat(out.fileno())
                if (not _same(folder, temp, written) or not stat.S_ISREG(now.st_mode)
                        or now.st_size != written.st_size or now.st_mtime_ns != written.st_mtime_ns
                        or now.st_ctime_ns != written.st_ctime_ns or now.st_nlink != 1):
                    raise OSError(errno.ESTALE, "Ha cambiado el archivo temporal.")
                try:
                    publish(folder, temp, name)
                except FileExistsError:
                    continue
                if not _same(folder, name, written):
                    raise OSError(errno.ESTALE, "El destino del ZIP ha cambiado.")
                return name
            raise FileExistsError(errno.EEXIST, "Ya existen demasiados ZIP con el mismo nombre.")
