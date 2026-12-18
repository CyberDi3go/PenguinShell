# SPDX-License-Identifier: GPL-3.0-or-later
"""Publish local files without replacing another entry or creating PRoot links."""
import ctypes as C
import errno
import os
import stat


def publish(folder: int, temp: str, target: str) -> None:
    # Penguin Shell's --link2symlink would make hard links invisible to Android.
    # A missing kernel/filesystem primitive must never cause a replacing rename.
    if any(not name or name in (".", "..") or "/" in name or "\0" in name for name in (temp, target)):
        raise ValueError("Nombre de salida no válido.")
    before = os.stat(temp, dir_fd=folder, follow_symlinks=False)
    if not stat.S_ISREG(before.st_mode) or before.st_nlink != 1:
        raise OSError(errno.ESTALE, "Archivo temporal sustituido")
    try:
        os.stat(target, dir_fd=folder, follow_symlinks=False)
    except FileNotFoundError:
        pass
    else:
        raise FileExistsError(errno.EEXIST, "El destino ya existe")
    try:
        rename = C.CDLL("libc.so.6", use_errno=True).renameat2
    except (OSError, AttributeError):
        raise ValueError("El sistema no permite guardar sin sobrescribir.") from None
    rename.argtypes = [C.c_int, C.c_char_p, C.c_int, C.c_char_p, C.c_uint]
    rename.restype = C.c_int
    if rename(folder, os.fsencode(temp), folder, os.fsencode(target), 1):  # RENAME_NOREPLACE
        code = C.get_errno()
        if code in (errno.ENOSYS, errno.EINVAL, errno.EOPNOTSUPP):
            raise ValueError("El sistema no permite guardar sin sobrescribir.")
        raise OSError(code, os.strerror(code))
    if not os.path.samestat(before, os.stat(target, dir_fd=folder, follow_symlinks=False)):
        raise OSError(errno.ESTALE, "El destino ha cambiado")
