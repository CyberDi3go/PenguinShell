# SPDX-License-Identifier: GPL-3.0-or-later
"""Entrypoint shared between the desktop menu and a private standalone terminal copy."""
import os
import sys


def main(args):
    os.umask(0o077)
    if args in (["--ventana"],["--proyectos"],["--versiones"]) or (not args and os.environ.get("DISPLAY")):
        try:
            import window
            from explorer import Explorer
            window.run(Explorer(os.environ["HOME"], initial=args[0] if args else ""))
            return 0
        except (RuntimeError, OSError, ImportError, AttributeError, KeyError):
            print("No se pudo abrir la ventana. Usa ps-archivos ayuda en una terminal.", file=sys.stderr)
            return 1
    import cli
    return cli.main(args)


if __name__ == "__main__":
    raise SystemExit(main(sys.argv[1:]))
