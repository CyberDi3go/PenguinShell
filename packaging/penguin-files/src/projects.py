# SPDX-License-Identifier: GPL-3.0-or-later
"""Explicit folder pins and new, never-replaced documents in a Debian home."""
from __future__ import annotations

import errno
import fcntl
import json
import os
import re
import secrets
import stat
import time
from contextlib import contextmanager

import catalog
from publish import publish

_MAX_PINS = 24
_STORE = (".local", "share", "penguin-archivos")
_FILE = "pines.json"
_MARKER = "penguin-archivos-pines-1"
_MAX_JSON = 256 << 10
_KINDS = ("nota", "tareas", "informe", "texto")
_SUBFOLDERS = ("Documentos", "Recursos", "Entregas")
_DAMAGED = "No se puede actualizar la lista de carpetas fijadas. Se conserva el archivo original."
_EXISTS = "El nombre ya existe. Elige otro para conservar el original."


def _parts(folder):
    if not isinstance(folder, str):
        raise ValueError("Carpeta no válida.")
    parts = folder.split("/") if folder else []
    if (len(parts) > catalog.MAX_DEPTH or
            any(not catalog._visible(p) or len(os.fsencode(p)) > 255 for p in parts) or
            len(os.fsencode(folder)) > 4095):
        raise ValueError("Elige una carpeta visible dentro de tu carpeta personal.")
    return parts


def _name(name):
    if (not isinstance(name, str) or not catalog._visible(name) or
            name.endswith(".") or len(os.fsencode(name)) > 255):
        raise ValueError("Usa un nombre visible de hasta 255 bytes, sin rutas ni caracteres de control.")


def validate(home: str, folder: str) -> str:
    """Validate a relative directory without following any links, including home."""
    with catalog._directory(home, _parts(folder)):
        return os.path.normpath(os.path.join(home, folder))


def _info(fd, name):
    try:
        return os.stat(name, dir_fd=fd, follow_symlinks=False)
    except FileNotFoundError:
        return None


def _same(before, after):
    return after is not None and os.path.samestat(before, after)


def _unchanged(before, after):
    return (_same(before, after) and after.st_nlink == 1 and
            after.st_size == before.st_size and after.st_mtime_ns == before.st_mtime_ns and
            after.st_ctime_ns == before.st_ctime_ns)


def _check_folder(home, parts, fd):
    with catalog._directory(home, parts) as current:
        if not os.path.samestat(os.fstat(fd), os.fstat(current)):
            raise OSError(errno.ESTALE, "La carpeta ha cambiado")


def _save(home, parts, fd, name, data, previous=None):
    """Only allow replacing a validated instance of the pin list under lock."""
    temp = ".penguin-" + secrets.token_hex(16) + ".part"
    flags = os.O_RDWR | os.O_CREAT | os.O_EXCL | os.O_NOFOLLOW | os.O_CLOEXEC
    new = os.open(temp, flags, 0o600, dir_fd=fd)
    with os.fdopen(new, "w+b") as output:
        original = os.fstat(new)
        try:
            output.write(data)
            output.flush()
            os.fsync(new)
            output.seek(0)
            if output.read(len(data) + 1) != data:
                raise OSError(errno.EIO, "No se pudo comprobar el archivo")
            _check_folder(home, parts, fd)
            now = os.fstat(new)
            if not _unchanged(now, _info(fd, temp)):
                raise OSError(errno.ESTALE, "El archivo temporal ha cambiado")
            if previous is None:
                try:
                    publish(fd, temp, name)
                except FileExistsError:
                    raise ValueError(_EXISTS) from None
            else:
                if tuple(parts) != _STORE or name != _FILE or not _unchanged(previous, _info(fd, name)):
                    raise ValueError(_DAMAGED)
                os.replace(temp, name, src_dir_fd=fd, dst_dir_fd=fd)
            if not _same(original, _info(fd, name)):
                raise OSError(errno.ESTALE, "El destino ha cambiado")
            return os.fstat(new)
        finally:
            if _same(original, _info(fd, temp)):
                os.unlink(temp, dir_fd=fd)


def _pin_record(pairs):
    # json.loads would otherwise accept duplicate keys and silently discard data.
    record = dict(pairs)
    if len(pairs) != 2 or set(record) != {"formato", "carpetas"}:
        raise ValueError(_DAMAGED)
    return record


def _read_pins(fd):
    previous = _info(fd, _FILE)
    if previous is None:
        return [], None
    if (not stat.S_ISREG(previous.st_mode) or previous.st_nlink != 1 or
            previous.st_size > _MAX_JSON):
        raise ValueError(_DAMAGED)
    with os.fdopen(os.open(_FILE, catalog._FILE, dir_fd=fd), "rb") as stream:
        if not _unchanged(previous, os.fstat(stream.fileno())):
            raise ValueError(_DAMAGED)
        raw = stream.read(_MAX_JSON + 1)
        if len(raw) != previous.st_size or not _unchanged(previous, os.fstat(stream.fileno())):
            raise ValueError(_DAMAGED)
    try:
        record = json.loads(raw.decode("utf-8"), object_pairs_hook=_pin_record)
        if not isinstance(record, dict):
            raise ValueError
        paths = record["carpetas"]
        if (record["formato"] != _MARKER or not isinstance(paths, list) or
                len(paths) > _MAX_PINS or not all(isinstance(p, str) for p in paths) or
                len(set(paths)) != len(paths)):
            raise ValueError
        for path in paths:
            _parts(path)
    except (ValueError, RecursionError):
        raise ValueError(_DAMAGED) from None
    return paths, previous


def _available(home, paths):
    visible = []
    for path in paths:
        try:
            validate(home, path)
        except OSError:
            continue
        visible.append(path)
    return visible


def pins(home: str) -> list[str]:
    """A read does not create files, prune the store or repair corrupt data."""
    try:
        with catalog._directory(home, _STORE) as fd:
            paths, _ = _read_pins(fd)
        return _available(home, paths)
    except (OSError, ValueError):
        return []


@contextmanager
def _locked_store(home):
    # Lock the directory itself so swapping pines.json does not change the lock.
    # No persistent lockfile and no inspection of neighbouring application data.
    with catalog._directory(home) as root:
        fd = os.dup(root)
        try:
            for part in _STORE:
                try:
                    os.mkdir(part, 0o700, dir_fd=fd)
                except FileExistsError:
                    pass
                child = os.open(part, catalog._DIR, dir_fd=fd)
                os.close(fd)
                fd = child
            deadline = time.monotonic() + 1.0
            while True:
                try:
                    fcntl.flock(fd, fcntl.LOCK_EX | fcntl.LOCK_NB)
                    break
                except BlockingIOError:
                    if time.monotonic() >= deadline:
                        raise ValueError("La lista de carpetas está ocupada. Inténtalo de nuevo.") from None
                    time.sleep(0.01)
            yield fd
        finally:
            os.close(fd)


def toggle(home: str, folder: str) -> bool:
    """Toggle one explicit pin. Return True when pinned, False when removed."""
    validate(home, folder)
    with _locked_store(home) as fd:
        paths, previous = _read_pins(fd)
        paths = _available(home, paths)
        adding = folder not in paths
        if adding:
            if len(paths) >= _MAX_PINS:
                raise ValueError("Puedes fijar hasta 24 carpetas. Quita una para continuar.")
            validate(home, folder)
            paths.append(folder)
        else:
            paths.remove(folder)
        data = json.dumps({"formato": _MARKER, "carpetas": paths}, ensure_ascii=False).encode("utf-8")
        _save(home, _STORE, fd, _FILE, data, previous)
        return adding


def _template(title, kind):
    if kind == "texto":
        return b""
    # Keep a filename from introducing links or HTML into rendered Markdown.
    title = re.sub(r"([*_~<>!#|{}\[\]\\`&])", r"\\\1", title)
    sections = {
        "nota": "## Ideas\n\n- \n\n## Próximo paso\n\n- [ ] ",
        "tareas": "## Por hacer\n\n- [ ] \n\n## En curso\n\n- [ ] \n\n## Terminadas\n",
        "informe": ("## Objetivo\n\n## Alcance\n\n## Procedimiento\n\n## Resultados\n\n"
                    "## Conclusiones\n\n## Próximos pasos\n\n- [ ] "),
        "proyecto": ("## Objetivo\n\n¿Qué resultado quieres entregar?\n\n"
                     "## Próximos pasos\n\n- [ ] Definir el alcance\n- [ ] Reunir los recursos\n"
                     "- [ ] Revisar la entrega\n\n## Carpetas\n\n"
                     "- **Documentos** para borradores y notas.\n"
                     "- **Recursos** para material de referencia.\n"
                     "- **Entregas** para versiones listas para compartir."),
    }
    return f"# {title}\n\n{sections[kind]}\n".encode("utf-8")


def create(home: str, folder: str, name: str, kind: str) -> catalog.Entry:
    """Create one visible document, preserving an explicit .md or .txt suffix."""
    _name(name)
    if kind not in _KINDS:
        raise ValueError("Elige nota, tareas, informe o texto.")
    title, ext = os.path.splitext(name)
    if not ext:
        name += ".txt" if kind == "texto" else ".md"
        _name(name)
    elif ext.lower() not in (".md", ".txt"):
        raise ValueError("Elige la extensión .md o .txt.")
    parts = _parts(folder)
    path = "/".join([*parts, name])
    if len(os.fsencode(path)) > 4095:
        raise ValueError("La ruta es demasiado larga. Elige una carpeta más cercana al inicio.")
    with catalog._directory(home, parts) as fd:
        info = _save(home, parts, fd, name, _template(title, kind))
        return catalog._entry(path, info)


def _remove_empty(fd, name, info):
    # Never recursively delete a project if another program added files.
    try:
        if info is not None and _same(info, _info(fd, name)):
            os.rmdir(name, dir_fd=fd)
    except OSError:
        pass


def new_project(home: str, name: str) -> catalog.Entry:
    """Create a fresh project at home without pinning it or merging directories."""
    _name(name)
    with catalog._directory(home) as root:
        try:
            os.mkdir(name, 0o700, dir_fd=root)
        except FileExistsError:
            raise ValueError(_EXISTS) from None
        original = _info(root, name)
        children = {}
        try:
            fd = os.open(name, catalog._DIR, dir_fd=root)
            try:
                if not _same(os.fstat(fd), original):
                    raise OSError(errno.ESTALE, "El proyecto ha cambiado")
                for sub in _SUBFOLDERS:
                    os.mkdir(sub, 0o700, dir_fd=fd)
                    children[sub] = _info(fd, sub)
                info = _save(home, [name], fd, "README.md", _template(name, "proyecto"))
                return catalog._entry(name + "/README.md", info)
            except BaseException:
                for sub, created in children.items():
                    _remove_empty(fd, sub, created)
                raise
            finally:
                os.close(fd)
        except BaseException:
            _remove_empty(root, name, original)
            raise
