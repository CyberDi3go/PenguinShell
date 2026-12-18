# SPDX-License-Identifier: GPL-3.0-or-later
"""Manual local revisions. No automatic pruning, external storage or encryption."""
from __future__ import annotations

import errno
import fcntl
import hashlib
import io
import os
import re
import secrets
import stat
import struct
import time
from contextlib import ExitStack, contextmanager
from dataclasses import dataclass
from functools import wraps
from typing import BinaryIO

import bundle
import catalog
from catalog import Cancel, Entry, _check, _directory, _parts, _read
from publish import publish

_ROOT = (".local", "share", "penguin-archivos", "historial-v1")
_TOKEN = re.compile("[0-9a-f]{16}")
_MAX_SIZE = 256 << 20
_MAX_TOTAL = 1 << 30
_MAX_COUNT = 512
# Magic, token, Unix nanoseconds, payload size, SHA-256, UTF-8 path length.
# The path and a checksum of the complete header precede the raw payload.
# Both checksums detect damage. Neither authenticates another local writer.
_HEADER = struct.Struct(">4s8sQQ32sH")
_BAD = "La versión está dañada o tiene un formato no válido."
_CHANGED = "El archivo o la carpeta han cambiado. Actualiza la lista y vuelve a intentarlo."


@dataclass(frozen=True)
class Revision:
    token: str
    path: str
    size: int
    sha256: str
    created: int


def _friendly(operation):
    """Do not surface paths from OS exceptions in the desktop or shell."""
    @wraps(operation)
    def run(*args, **kwargs):
        try:
            return operation(*args, **kwargs)
        except InterruptedError:
            raise
        except UnicodeError:
            raise ValueError("Se necesita texto UTF-8 válido.") from None
        except OSError as exc:
            if exc.errno in (errno.ENOSPC, errno.EDQUOT):
                raise ValueError("Espacio insuficiente. Se reservan 64 MiB libres.") from None
            if exc.errno == errno.ESTALE:
                raise ValueError(_CHANGED) from None
            raise ValueError("No se pudo acceder al archivo o al historial. Revisa los permisos y la ruta.") from None
    return run


def _path(path: str) -> bytes:
    if not isinstance(path, str) or len(path) > 4095:
        raise ValueError("Ruta de archivo no válida.")
    try:
        parts = _parts(path)
        raw = path.encode("utf-8")
        if len(raw) <= 4095 and all(len(p.encode("utf-8")) <= 255 for p in parts):
            return raw
    except (OSError, UnicodeError):
        pass
    raise ValueError("Ruta de archivo no válida.")


@contextmanager
def _store(home: str, create=False):
    with _directory(home) as root:
        fd = os.dup(root)
        try:
            for name in _ROOT:
                if create:
                    try:
                        os.mkdir(name, 0o700, dir_fd=fd)
                    except FileExistsError:
                        pass
                child = os.open(name, catalog._DIR, dir_fd=fd)
                os.close(fd)
                fd = child
            if os.fstat(fd).st_mode & 0o077:
                raise ValueError("La carpeta del historial necesita permisos privados (0700).")
            if create:
                # Concurrent CLI and desktop saves share the same quota.
                try:
                    fcntl.flock(fd, fcntl.LOCK_EX | fcntl.LOCK_NB)
                except BlockingIOError:
                    raise ValueError("Ya se está guardando otra versión. Prueba de nuevo en unos segundos.") from None
            yield fd
        finally:
            os.close(fd)


def _paths(folder: int, cancel: Cancel):
    with os.scandir(folder) as files:
        for i, item in enumerate(files):
            _check(cancel)
            if i >= 4096:
                raise ValueError("Hay demasiadas entradas en la carpeta del historial.")
            if item.name.endswith(".rev") and _TOKEN.fullmatch(item.name[:-4]):
                yield item


def _quota(folder: int, size: int, cancel: Cancel):
    used = 0
    for i, item in enumerate(_paths(folder, cancel), 1):
        if i >= _MAX_COUNT:
            raise ValueError("El historial admite hasta 512 versiones. Se conservan las anteriores.")
        used += item.stat(follow_symlinks=False).st_size
    if used + size > _MAX_TOTAL:
        raise ValueError("No cabe otra copia en el límite de 1 GiB del historial.")


def _metadata(src: BinaryIO, token: str, size: int) -> tuple[int, Revision]:
    raw = src.read(_HEADER.size)
    if len(raw) != _HEADER.size:
        raise ValueError(_BAD)
    magic, key, stamp, length, digest, count = _HEADER.unpack(raw)
    if (magic != b"PSH1" or key.hex() != token or not 1 <= count <= 4095
            or length > _MAX_SIZE or size != _HEADER.size + count + 32 + length):
        raise ValueError(_BAD)
    name = src.read(count)
    if src.read(32) != hashlib.sha256(raw + name).digest():
        raise ValueError(_BAD)
    try:
        path = name.decode("utf-8")
    except UnicodeDecodeError:
        raise ValueError(_BAD) from None
    _path(path)
    return stamp, Revision(token, path, length, digest.hex(), stamp // 1_000_000_000)


def _stable(folder: int, name: str, before: os.stat_result) -> None:
    now = os.stat(name, dir_fd=folder, follow_symlinks=False)
    if (not os.path.samestat(before, now) or now.st_size != before.st_size
            or now.st_mtime_ns != before.st_mtime_ns or now.st_ctime_ns != before.st_ctime_ns
            or now.st_nlink != 1 or now.st_mode & 0o077 or not stat.S_ISREG(now.st_mode)):
        raise ValueError(_CHANGED)


@contextmanager
def _record(folder: int, token: str):
    name = token + ".rev"
    before = os.stat(name, dir_fd=folder, follow_symlinks=False)
    if not stat.S_ISREG(before.st_mode) or before.st_nlink != 1 or before.st_mode & 0o077:
        raise ValueError("La versión debe ser un archivo privado sin enlaces.")
    with os.fdopen(os.open(name, catalog._FILE, dir_fd=folder), "rb") as src:
        if not os.path.samestat(before, os.fstat(src.fileno())):
            raise ValueError(_CHANGED)
        stamp, revision = _metadata(src, token, before.st_size)
        yield src, revision, stamp
        _stable(folder, name, before)


@contextmanager
def _version(home: str, token: str, cancel: Cancel, *, expected: Revision | None = None):
    _check(cancel)
    if not isinstance(token, str) or not _TOKEN.fullmatch(token):
        raise ValueError("Usa el identificador de 16 dígitos hexadecimales de la versión.")
    try:
        with _store(home) as folder, _record(folder, token) as (src, revision, _):
            if expected is not None and revision != expected:
                raise ValueError(_CHANGED)
            yield src, revision
            _same_directory(home, _ROOT, folder)
    except FileNotFoundError:
        raise ValueError("No se encontró la versión en el historial.") from None


@_friendly
def revisions(home: str, cancel: Cancel, path: str | None = None) -> list[Revision]:
    """Read metadata only. An unreadable revision cannot hide the healthy ones."""
    _check(cancel)
    if path is not None:
        _path(path)
    rows = []
    try:
        with _store(home) as folder:
            for item in _paths(folder, cancel):
                try:
                    with _record(folder, item.name[:-4]) as (_, revision, stamp):
                        pass
                except (ValueError, FileNotFoundError, PermissionError):
                    continue
                if path is None or revision.path == path:
                    rows.append((stamp, revision))
    except FileNotFoundError:
        return []
    rows.sort(key=lambda pair: pair[0], reverse=True)
    return [revision for _, revision in rows]


def _copy(src: BinaryIO, size: int, cancel: Cancel, out: BinaryIO | None = None) -> bytes:
    digest = hashlib.sha256()
    copied = 0
    for block in _read(src, size, cancel):
        if out is not None:
            out.write(block)
        digest.update(block)
        copied += len(block)
        if copied % (4 << 20) == 0 and out is not None and not isinstance(out, io.BytesIO):
            bundle._space(out.fileno(), 0)
    if src.read(1):
        raise ValueError(_CHANGED)
    return digest.digest()


def _verify(src: BinaryIO, revision: Revision, cancel: Cancel, out: BinaryIO | None = None):
    if _copy(src, revision.size, cancel, out).hex() != revision.sha256:
        raise ValueError("La huella SHA-256 no coincide con los datos guardados.")


def _sync(out: BinaryIO) -> os.stat_result:
    out.flush()
    os.fsync(out.fileno())
    bundle._space(out.fileno(), 0)
    out.seek(0)
    return os.fstat(out.fileno())


def _same_directory(home: str, parts: tuple[str, ...], folder: int) -> None:
    with _directory(home, parts) as current:
        if not os.path.samestat(os.fstat(current), os.fstat(folder)):
            raise ValueError(_CHANGED)


def _commit(home: str, parts: tuple[str, ...], folder: int, temp: str,
            written: os.stat_result, target: str, cancel: Cancel) -> None:
    _check(cancel)
    _same_directory(home, parts, folder)
    _stable(folder, temp, written)
    publish(folder, temp, target)


@_friendly
def snapshot(home: str, entry: Entry, cancel: Cancel) -> Revision:
    _check(cancel)
    name = _path(entry.path)
    if not 0 <= entry.size <= _MAX_SIZE:
        raise ValueError("Se admiten versiones de hasta 256 MiB por archivo.")
    offset = _HEADER.size + len(name) + 32
    with _store(home, create=True) as folder:
        _quota(folder, entry.size + offset, cancel)
        bundle._space(folder, entry.size + offset)
        with bundle._temporary(folder) as (temp, out):
            out.seek(offset)
            with catalog.open_entry(home, entry) as src:
                digest = _copy(src, entry.size, cancel, out)
            token = secrets.token_hex(8)
            header = _HEADER.pack(b"PSH1", bytes.fromhex(token), time.time_ns(), entry.size, digest, len(name)) + name
            out.seek(0)
            out.write(header + hashlib.sha256(header).digest())
            written = _sync(out)
            _, revision = _metadata(out, token, written.st_size)
            if revision.path != entry.path or revision.sha256 != digest.hex():
                raise ValueError(_BAD)
            _verify(out, revision, cancel)
            try:
                _commit(home, _ROOT, folder, temp, written, token + ".rev", cancel)
            except FileExistsError:
                raise ValueError("Ese identificador de versión ya existe. Vuelve a intentarlo.") from None
            return revision


@_friendly
def check(home: str, token: str, cancel: Cancel, *, expected: Revision | None = None) -> str:
    with _version(home, token, cancel, expected=expected) as (src, revision):
        _verify(src, revision, cancel)
        return revision.sha256


@_friendly
def restore(home: str, token: str, cancel: Cancel, *, expected: Revision | None = None) -> str:
    """Always recover into a new private file at HOME, never the source path."""
    _check(cancel)
    with _directory(home) as folder, ExitStack() as storage:
        with _version(home, token, cancel, expected=expected) as (src, revision):
            bundle._space(folder, revision.size)
            # Validate the source before opening a temporary file. Close and
            # recheck the record before the new copy becomes visible.
            temp, out = storage.enter_context(bundle._temporary(folder))
            _verify(src, revision, cancel, out)
        written = _sync(out)
        _verify(out, revision, cancel)
        # Keep the extension even when the basename already fills NAME_MAX.
        tail = revision.path.split("/")[-1].encode("utf-8")[-220:].decode("utf-8", "ignore")
        for i in range(1, 1000):
            target = ("Recuperado-" if i == 1 else f"Recuperado-{i}-") + tail
            if target == revision.path:
                continue
            try:
                _commit(home, (), folder, temp, written, target, cancel)
                return target
            except FileExistsError:
                continue
        raise ValueError("Hay demasiadas copias con el mismo nombre en tu carpeta personal.")


@_friendly
def compare(home: str, token: str, cancel: Cancel, *, expected: Revision | None = None) -> str:
    """Compare a verified snapshot in memory against the current visible file."""
    with _version(home, token, cancel, expected=expected) as (src, revision):
        try:
            current = catalog.resolve(home, revision.path)
        except OSError:
            raise ValueError("El archivo actual no está disponible. Puedes recuperar una copia.") from None
        if max(current.size, revision.size) > bundle._COMPARE:
            raise ValueError("La comparación admite hasta 256 KiB por archivo.")
        saved = io.BytesIO()
        _verify(src, revision, cancel, saved)
    raw = saved.getvalue()
    if b"\0" in raw:
        raise ValueError("Archivo binario. Elige un documento de texto UTF-8.")
    a = bundle._lines(raw.decode("utf-8"))
    b = bundle._lines(bundle._text(home, current, bundle._COMPARE, cancel))
    return bundle.diff(a, b, "Versión " + token, "Actual · " + current.path, cancel)
