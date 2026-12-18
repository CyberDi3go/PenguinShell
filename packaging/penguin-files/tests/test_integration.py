# SPDX-License-Identifier: GPL-3.0-or-later
"""Run only the generated application fragment in a fresh test directory."""
import configparser
import errno
import io
import json
import os
from pathlib import Path
import shlex
import shutil
import stat
import subprocess
import sys
import tempfile
import unittest
from unittest.mock import patch
import zipfile

import demo
import explorer
import integrate
import publish
import terminal


class Integration(unittest.TestCase):
    def setUp(self):
        root = tempfile.TemporaryDirectory()
        self.addCleanup(root.cleanup)
        self.root = Path(root.name)
        self.session = self.root / "r.abc123"
        self.home = self.root / "home"
        self.home.mkdir()
        (self.session / "bin").mkdir(parents=True)
        self.command = self.session / "bin/ps-archivos"
        self.env = {"HOME": str(self.home), "PATH": "/usr/bin:/bin", "LANG": "C.UTF-8"}

    def start(self, code=None):
        body = integrate.snippet() if code is None else code
        proc = subprocess.run(["/bin/bash", "--noprofile", "--norc", "-s", "--", str(self.session)],
            input=b'set -euo pipefail\numask 077\nr=$1\n' + body + b'echo "${XDG_DATA_DIRS:-absent}"\n',
            cwd=self.home, env=self.env, stdout=subprocess.PIPE, stderr=subprocess.PIPE, check=True)
        return proc.stdout.decode().strip()

    def test_menu_entry_and_isolation(self):
        self.assertEqual(self.start(), str(self.session / "share") + ":/usr/local/share:/usr/share")
        menu = self.session / "share/applications/org.penguinshell.Archivos.desktop"
        project = menu.with_name("org.penguinshell.Proyectos.desktop")
        self.assertIn(' --proyectos',project.read_text())
        self.assertTrue((self.session/"share/proyectos.svg").is_file())
        if shutil.which("desktop-file-validate"):
            subprocess.run(["desktop-file-validate",project],check=True)
        info = configparser.ConfigParser(interpolation=None)
        info.read(menu)
        item = info["Desktop Entry"]
        self.assertEqual(item["Name"], "Penguin Archivos")
        self.assertEqual(shlex.split(item["Exec"]), ["/usr/bin/python3", "-I", str(self.command), "--ventana"])
        self.assertTrue(Path(item["Icon"]).is_file())
        if shutil.which("desktop-file-validate"):
            subprocess.run(["desktop-file-validate", menu], check=True)
        self.assertEqual(stat.S_IMODE(self.command.stat().st_mode), 0o700)
        self.assertEqual(list(self.home.iterdir()), [])
        self.assertEqual(self.command.read_bytes(), integrate.command())

    def test_edited_payload_will_not_enable_tool(self):
        code = integrate.snippet().replace(b"sum%% *} == ", b"sum%% *} == deadbeef")
        self.assertEqual(self.start(code), "absent")
        self.assertFalse(os.access(self.command, os.X_OK))
        self.assertFalse(list(self.session.glob("share/applications/*.desktop")))

    def test_full_session_source_and_zip(self):
        code = integrate.script()
        self.assertEqual(code.replace(integrate.snippet(), b""), (integrate.HERE / "start-xfce.base").read_bytes())
        self.assertEqual(integrate.command(), integrate.command())
        with zipfile.ZipFile(io.BytesIO(integrate.command())) as z:
            self.assertIsNone(z.testzip())
            self.assertEqual({i.name for i in (integrate.HERE / "src").glob("*.py")}, set(z.namelist()))
            for name in z.namelist():
                self.assertEqual(z.read(name), (integrate.HERE / "src" / name).read_bytes())

    def test_cli_isolated_in_project_and_bundle(self):
        self.start()
        folder = self.home / "área uno"
        folder.mkdir()
        (folder / "texto").write_bytes(b"first\nsecond\n")
        (folder / "catalog.py").write_text("raise RuntimeError('wrong import')")
        env = dict(self.env, PYTHONPATH=str(folder))
        def run(*args):
            data = subprocess.check_output([self.command, "--json", *args], env=env, cwd=folder)
            return json.loads(data)
        self.assertEqual(run("texto", "SECOND")["resultados"][0]["linea"], 2)
        with patch("os.link", side_effect=AssertionError):
            info = run("zip", "./texto")
        file = self.home / info["ruta"]
        self.assertTrue(file.is_file() and not file.is_symlink())
        self.assertEqual(file.stat().st_nlink, 1)
        with zipfile.ZipFile(file) as z:
            self.assertEqual(z.read("área uno/texto"), b"first\nsecond\n")
        self.assertFalse(list(self.home.rglob("__pycache__")))

    def test_standalone_opt_in_preserve_earlier_copy(self):
        self.start()
        user = self.home / ".local/bin/ps-archivos"
        with patch.object(sys, "argv", [str(self.command)]), patch("os.link", side_effect=AssertionError):
            terminal.install(str(self.home), lambda: False)
            self.assertEqual(user.read_bytes(), self.command.read_bytes())
            self.assertFalse(user.is_symlink())
            self.assertEqual(user.stat().st_mode & 0o777, 0o700)
            self.assertIn(b"duplicados", subprocess.check_output([user, "ayuda"], env=self.env, cwd=self.home))
            user.write_bytes(b"my own command")
            with self.assertRaises(ValueError):
                terminal.install(str(self.home), lambda: False)
            self.assertEqual(user.read_bytes(), b"my own command")
            self.assertEqual(list(user.parent.iterdir()), [user])
            self.assertFalse((self.home / ".bashrc").exists())

    def test_install_refuses_linked_folders_and_command(self):
        self.start()
        dest = self.root / "outside"
        dest.mkdir()
        alias = self.home / ".local"
        alias.symlink_to(dest)
        with patch.object(sys, "argv", [str(self.command)]):
            with self.assertRaises(OSError):
                terminal.install(str(self.home), lambda: False)
            self.assertEqual(list(dest.iterdir()), [])
            alias.unlink()
            (alias / "bin").mkdir(parents=True)
            file = dest / "keep"
            file.write_bytes(b"keep")
            (alias / "bin/ps-archivos").symlink_to(file)
            with self.assertRaises(ValueError):
                terminal.install(str(self.home), lambda: False)
            self.assertEqual(file.read_bytes(), b"keep")

    def test_unsupported_atomic_rename_aborts_cleanly(self):
        self.start()
        with patch.object(sys, "argv", [str(self.command)]), patch("publish.C.CDLL", side_effect=OSError(errno.ENOSYS,"test")):
            with self.assertRaises(ValueError):
                terminal.install(str(self.home), lambda: False)
            self.assertFalse(list((self.home / ".local/bin").iterdir()))

    def test_repaint_after_zip_keeps_actual_name(self):
        (self.home / "demo").write_text("hola")
        app = explorer.Explorer(str(self.home))
        self.addCleanup(app.close)
        demo.settle(app)
        for action in ("select:0", "pack", "confirm"):
            app.action_for(action)
            demo.settle(app)
        self.assertEqual(app.page, "packed")
        name = app.body[0]
        self.assertTrue((self.home / name).is_file())
        for size in ((380,600),(700,320),(930,690),(732,1036)):
            demo.render(app, self.root / "output.png", *size)
            self.assertIn("~/" + name, app.body)
