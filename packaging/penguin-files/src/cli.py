# SPDX-License-Identifier: GPL-3.0-or-later
"""Terminal commands for the private Debian file desk."""

import errno
import json
import os
import re
import sys
import time
import unicodedata

import bundle
import catalog
import history
import projects


_HELP = """Penguin Shell · Archivos
ps-archivos [--json] [-n N] [--pagina N] ORDEN [DATOS]

Proyectos
  proyecto NOMBRE       Crea una carpeta en ~/ con README.md y subcarpetas
  nuevo TIPO RUTA       Crea un documento sin sobrescribir otro
  fijar CARPETA         Fija o quita la carpeta de favoritos
  proyectos             Lista las carpetas fijadas

Versiones locales
  guardar RUTA          Guarda una copia privada sin cifrar y muestra su ID
  versiones [RUTA]      Lista versiones recientes, con filtro por ruta
  cambios ID            Compara la versión con el texto actual
  verificar ID          Comprueba la copia y muestra su SHA-256
  recuperar ID          Crea una copia nueva en ~/ y conserva el original

Archivos
  recientes             Últimos cambios
  grandes               Archivos de mayor tamaño
  buscar TEXTO          Busca palabras en la ruta
  texto TEXTO           Busca en el contenido y muestra la línea
  duplicados            Agrupa copias por tamaño y SHA-256
  ver RUTA              Vista previa de texto
  diferencias A B       Compara dos archivos de texto
  sha256 RUTA           Calcula la huella de un archivo
  zip RUTA [RUTA…]      Guarda un ZIP privado sin cifrar en ~/
  ayuda                 Muestra esta guía

Tipos de documento · nota, tareas, informe o texto. Usa .md o .txt.
Sin extensión, texto crea .txt y las otras plantillas crean .md.
Las rutas parten de ~/ por defecto. Usa ./ para la carpeta actual.
Las rutas absolutas deben estar dentro de tu carpeta personal.
Se omiten nombres ocultos y enlaces. Usa -- antes de nombres con guion.
En listados, -n o --limite acepta de 1 a 300 filas (20 por defecto).
Usa --pagina 2 para ver las siguientes filas con el mismo límite.

  ps-archivos proyecto "Mi proyecto"
  ps-archivos fijar "Mi proyecto"
  ps-archivos nuevo tareas "Mi proyecto/Plan.md"
  ps-archivos guardar "Mi proyecto/Plan.md"
  ps-archivos --json -n 5 versiones
  ps-archivos texto "fecha de entrega"
  ps-archivos zip "Mis notas.txt" Documentos/informe.pdf"""

_LISTS = {"recientes", "grandes", "buscar", "texto", "duplicados", "versiones", "proyectos"}
_BY_ID = {"cambios", "verificar", "recuperar"}
_PROJECTS = {"nuevo", "proyecto", "fijar", "proyectos"}
_HISTORY = _BY_ID | {"guardar", "versiones"}
_USAGE = {
    "ver": "RUTA", "sha256": "RUTA", "diferencias": "A B", "zip": "RUTA [RUTA…]",
    "buscar": "TEXTO", "texto": "TEXTO", "recientes": "", "grandes": "", "duplicados": "",
    "versiones": "[RUTA]", "guardar": "RUTA", "cambios": "ID", "verificar": "ID", "recuperar": "ID",
    "nuevo": "TIPO RUTA", "proyecto": "NOMBRE", "fijar": "CARPETA", "proyectos": "",
}
_TITLES = {
    "recientes": "Últimos cambios", "grandes": "Mayor tamaño",
    "buscar": "Por nombre", "texto": "En el contenido", "duplicados": "Archivos duplicados",
    "versiones": "Versiones locales", "proyectos": "Carpetas fijadas",
}


class _Usage(Exception):
    pass


def _unsafe(ch):
    return unicodedata.category(ch) in {"Cc", "Cf", "Cs", "Zl", "Zp"}


def _plain(value):
    # File content never supplies escape sequences, even with color enabled.
    return "".join(ch if ch == "\n" or not _unsafe(ch) else "�" for ch in value)


def _accent(value):
    if sys.stdout.isatty() and "NO_COLOR" not in os.environ and os.getenv("TERM") != "dumb":
        return "\033[1;36m" + value + "\033[0m"
    return value


def _parse(argv, options):
    args = []
    limit = None
    it = iter(argv)
    for word in it:
        if word == "--":
            args.extend(it)
            break
        if word == "--json":
            continue
        if word in ("-h", "--help"):
            options["help"] = True
        elif word in ("-n", "--limite"):
            n = next(it, "")
            if not (n.isascii() and n.isdigit() and len(n) <= 3 and 1 <= int(n) <= 300):
                raise _Usage("Elige entre 1 y 300 filas con -n.")
            limit = int(n)
        elif word == "--pagina":
            n = next(it, "")
            if not (n.isascii() and n.isdigit() and len(n) <= 6 and int(n) > 0):
                raise _Usage("Elige una página a partir de 1, con un máximo de seis dígitos.")
            options["page"] = int(n)
        elif word.startswith("-"):
            raise _Usage("Opción desconocida. Usa -- antes de un nombre que empiece por guion.")
        else:
            args.append(word)
    if options.get("help") or not args or args == ["ayuda"]:
        return "ayuda", [], 0
    command = args.pop(0)
    if command not in _USAGE:
        raise _Usage("Orden desconocida. Prueba ps-archivos ayuda.")
    if (limit is not None or "page" in options) and command not in _LISTS:
        raise _Usage("Las opciones -n y --pagina solo se aplican a los listados.")
    if len(args) > 4096 or any(not word.strip() or any(map(_unsafe, word)) for word in args):
        raise _Usage("Revisa los nombres y el número de argumentos.")
    if command in ("texto", "buscar"):
        args = [" ".join(args)] if args else []
        if args and len(args[0]) > 512:
            raise _Usage("Limita la búsqueda a 512 caracteres.")
    required = 1 if command == "zip" else len(_USAGE[command].split())
    valid = len(args) == required
    if command == "zip":
        valid = bool(args)
    elif command == "versiones":
        valid = len(args) <= 1
    if not valid:
        raise _Usage(("Uso · ps-archivos " + command + " " + _USAGE[command]).rstrip())
    if command in _BY_ID:
        if not re.fullmatch(r"[a-fA-F0-9]{16}", args[0]):
            raise _Usage("Copia el ID completo de 16 dígitos hexadecimales de ps-archivos versiones.")
        args[0] = args[0].lower()
    if command == "nuevo" and args[0] not in ("nota", "tareas", "informe", "texto"):
        raise _Usage("Elige el tipo nota, tareas, informe o texto.")
    if command == "proyecto" and "/" in args[0]:
        raise _Usage("Indica un nombre de carpeta para crear el proyecto en tu carpeta personal.")
    return command, args, limit or 20


def _relative(home, path, *, folder=False):
    if ".." in path.split("/"):
        raise _Usage("Usa una ruta dentro de tu carpeta personal, sin subir de nivel.")
    if folder:
        if path in ("~", "~/"):
            return ""
        if path in (".", "./"):
            path = os.getcwd()
        if path.rstrip("/") == home:
            return ""
        path = path.removesuffix("/")
    if path.startswith("./"):
        path = os.path.join(os.getcwd(), path[2:])
    if os.path.isabs(path):
        prefix = home.rstrip("/") + "/"
        if not path.startswith(prefix):
            raise _Usage("Solo se admiten archivos de tu carpeta personal.")
        path = path[len(prefix):]
    elif path.startswith("~/"):
        path = path[2:]
    if not path or path.startswith("/") or path.endswith("/"):
        raise _Usage("Selecciona un archivo dentro de tu carpeta personal.")
    if any(not component or component == "." for component in path.split("/")):
        raise _Usage("Usa una ruta sin componentes vacíos.")
    return path


def _record(entry, **fields):
    return dict(ruta=entry.path, bytes=entry.size, mtime_ns=entry.mtime_ns, **fields)


def _version(item):
    return dict(id=item.token, ruta=item.path, bytes=item.size, sha256=item.sha256, creado=item.created)


def _listing(home, command, args, limit, page, cancel):
    start = (page - 1) * limit
    window = slice(start, start + limit)
    if command == "proyectos":
        pins = projects.pins(home)
        return [dict(ruta=folder) for folder in pins[window]], len(pins), False
    if command == "versiones":
        # A saved version remains useful even if the original has disappeared.
        path = _relative(home, args[0]) if args else None
        versions = history.revisions(home, cancel, path)
        return [_version(item) for item in versions[window]], len(versions), False
    entries, partial = catalog.scan(home, cancel)
    if command == "texto":
        hits, clipped = catalog.find_text(home, entries, args[0], cancel)
        rows = [_record(entry, linea=n, extracto=text) for entry, n, text in hits[window]]
        return rows, len(hits), partial or clipped
    if command == "duplicados":
        groups, clipped = catalog.duplicates(home, entries, cancel)
        rows = []
        for number, group in enumerate(groups, 1):
            if start >= len(group):
                start -= len(group)
                continue
            subset = group[start:start + limit - len(rows)]
            rows.extend(_record(entry, grupo=number, copias=len(group)) for entry in subset)
            start = 0
            if len(rows) == limit:
                break
        return rows, sum(map(len, groups)), partial or clipped
    if command == "grandes":
        entries = sorted(entries, key=lambda e: (-e.size, e.path))
    elif command == "buscar":
        entries = catalog.search(entries, args[0])
    return [_record(entry) for entry in entries[window]], len(entries), partial


def _size(n):
    if n < 1024:
        return f"{n} B"
    for unit in ("KiB", "MiB", "GiB", "TiB", "PiB", "EiB"):
        n /= 1024
        if n < 1024:
            break
    return f"{n:.1f} {unit}"


def _when(ns):
    try:
        return time.strftime("%Y-%m-%d %H:%M", time.localtime(ns // 1_000_000_000))
    except (ValueError, OverflowError, OSError):
        return "Fecha desconocida"


def _display(command, rows, total, partial, page, pages):
    print(_accent(_TITLES[command]) + f" · {len(rows)} de {total}")
    if not rows and total:
        print(f"Página fuera de rango. Elige una página entre 1 y {pages}.")
    elif not rows:
        print({"proyectos": "Usa ps-archivos fijar CARPETA para añadir un favorito.",
               "versiones": "Usa ps-archivos guardar RUTA para crear una versión."}.get(command, "Sin resultados."))
    group = None
    for row in rows:
        path = _plain(row["ruta"])
        if command == "proyectos":
            print("  " + _accent("~/" + path))
        elif command == "versiones":
            print(_accent(path))
            print(f"  {_plain(row['id'])}  {_when(row['creado'] * 1_000_000_000)}  {_size(row['bytes'])}")
        elif command == "texto":
            print(f"{_accent(path)} · línea {row['linea']}")
            print("  " + _plain(row["extracto"]))
        elif command == "duplicados":
            if row["grupo"] != group:
                group = row["grupo"]
                print(_accent(f"Grupo {group}") + f" · {row['copias']} copias · {_size(row['bytes'])} cada una")
            print("  " + path)
        else:
            print(f"{_size(row['bytes']):>10}  {_when(row['mtime_ns'])}  {_accent(path)}")
    if rows and pages > 1:
        hint = f" · Siguiente con --pagina {page + 1}" if page < pages else ""
        print(f"Página {page} de {pages}{hint}")
    if partial:
        print("Revisión parcial. Se alcanzó un límite o algún archivo no se pudo leer.", file=sys.stderr)


def _emit(data, error=False):
    # A single JSON object per command. No locale dependence, even for filenames.
    print(json.dumps(data, ensure_ascii=True, separators=(",", ":")), file=sys.stderr if error else sys.stdout)


def _workspace(home, command, args, cancel):
    value = args[0]
    if command == "fijar":
        folder = _relative(home, value, folder=True)
        pinned = projects.toggle(home, folder)
        action = "Carpeta fijada" if pinned else "Carpeta quitada de favoritos"
        return dict(ruta=folder, fijada=pinned), f"{action} · ~/{folder}"
    if command == "proyecto":
        readme = projects.new_project(home, value)
        folder = os.path.dirname(readme.path)
        return dict(ruta=folder, documento=readme.path), f"Proyecto creado · ~/{folder}\nDocumento inicial · ~/{readme.path}"
    if command == "nuevo":
        folder, name = os.path.split(_relative(home, args[1]))
        entry = projects.create(home, folder, name, value)
        return _record(entry, tipo=value), f"Documento creado · ~/{entry.path}"
    if command == "guardar":
        entry = catalog.resolve(home, _relative(home, value))
        item = history.snapshot(home, entry, cancel)
        return _version(item), (f"Versión local sin cifrar · {item.path}\nID · {item.token}\n"
                                f"Para consultar cambios, usa ps-archivos cambios {item.token}")
    if command == "recuperar":
        path = history.restore(home, value, cancel)
        return dict(id=value, ruta=path), f"Copia recuperada · ~/{path}"
    if command == "verificar":
        sha = history.check(home, value, cancel)
        return dict(id=value, sha256=sha, verificada=True), f"Versión verificada · {value}\nSHA-256 · {sha}"
    diff = history.compare(home, value, cancel)
    return dict(id=value, diferencias=diff), diff


def _file_command(home, command, args, cancel):
    files = [catalog.resolve(home, _relative(home, name)) for name in args]
    if command == "sha256":
        sha = catalog.digest(home, files[0], cancel)
        return dict(ruta=files[0].path, sha256=sha), sha + "  " + files[0].path
    if command == "zip":
        unique = {item.path: item for item in files}
        name = bundle.write_zip(home, list(unique.values()), cancel)
        count = "1 archivo" if len(unique) == 1 else f"{len(unique)} archivos"
        message = (f"ZIP sin cifrar · {count}\n~/{name}\n"
                   "Para exportarlo, abre Archivos → Intercambio en el launcher.")
        return dict(ruta=name, archivos=len(unique)), message
    if command == "diferencias":
        message = bundle.compare(home, files[0], files[1], cancel)
        return dict(diferencias=message), message
    message = bundle.preview(home, files[0], cancel)
    return dict(ruta=files[0].path, vista=message), message


def _run(command, args, limit, as_json, page):
    if command == "ayuda":
        if as_json:
            _emit({"comando": command, "ayuda": _HELP})
        else:
            print(_HELP)
        return
    home = os.environ.get("HOME", "")
    if not os.path.isabs(home) or ".." in home.split("/") or not home.strip("/."):
        raise _Usage("Abre tu sesión de usuario de Debian para acceder a los archivos.")
    home = os.path.normpath(home)
    # Ctrl+C raises KeyboardInterrupt synchronously in the CLI.
    def cancel():
        return False

    if command in _LISTS:
        rows, total, partial = _listing(home, command, args, limit, page, cancel)
        pages = (total + limit - 1) // limit
        if as_json:
            _emit(dict(comando=command, resultados=rows, total=total, parcial=partial, truncado=len(rows) < total,
                       pagina=page, paginas=pages))
        else:
            _display(command, rows, total, partial, page, pages)
        return

    if command in _HISTORY or command in _PROJECTS:
        details, message = _workspace(home, command, args, cancel)
    else:
        details, message = _file_command(home, command, args, cancel)
    if as_json:
        _emit(dict(comando=command, **details))
    else:
        print(_plain(message), end="" if message.endswith("\n") else "\n")


def main(argv: list[str]) -> int:
    flags = argv[:argv.index("--")] if "--" in argv else argv
    options = {"json": "--json" in flags}
    command = None
    try:
        command, args, limit = _parse(argv, options)
        _run(command, args, limit, options["json"], options.get("page", 1))
        return 0
    except _Usage as e:
        status, message = 2, str(e)
    except (KeyboardInterrupt, InterruptedError):
        status, message = 130, "Operación cancelada."
    except BrokenPipeError:
        return 141
    except OSError as e:
        status = 1
        if e.errno in (errno.ENOSPC, errno.EDQUOT):
            message = "Espacio insuficiente para crear la copia."
        elif e.errno == errno.ESTALE:
            message = "El archivo cambió durante la lectura. Guarda los cambios y repite la operación."
        elif e.errno == errno.EEXIST:
            message = "Ya existe ese nombre. Elige otro para conservar el original."
        elif e.errno == errno.EINVAL:
            message = "Elige una ruta visible de tu carpeta personal. Se excluyen los enlaces."
        else:
            message = "Comprueba la ruta, los permisos y que el archivo siga disponible."
    except (ValueError, OverflowError) as e:
        status, message = 1, "Revisa el formato y el tamaño de los archivos seleccionados."
        if command in (_HISTORY | _PROJECTS) and type(e) is ValueError and str(e):
            # Only these two modules deliberately raise fixed, user-facing messages.
            message = _plain(str(e))
    if options.get("json"):
        _emit(dict(error=message, codigo=status), error=True)
    else:
        print("Penguin · " + message, file=sys.stderr)
    return status


if __name__ == "__main__":
    raise SystemExit(main(sys.argv[1:]))
