# SPDX-License-Identifier: GPL-3.0-or-later
import errno
import json
import os
import stat
import tempfile
import unittest
from concurrent.futures import ThreadPoolExecutor
from pathlib import Path
from unittest.mock import patch

import catalog
import projects


class Projects(unittest.TestCase):
    def setUp(self):
        temp = tempfile.TemporaryDirectory()
        self.addCleanup(temp.cleanup)
        self.root = Path(temp.name)
        self.home = self.root / "user"
        self.home.mkdir()
        self.other = self.root / "otros"
        self.other.mkdir()
        self.store = self.home / ".local/share/penguin-archivos"
        self.index = self.store / "pines.json"
        self.enterContext(patch("os.link", side_effect=AssertionError("hard links disabled")))

    def test_listing_never_creates_anything(self):
        self.assertEqual(projects.pins(self.home), [])
        self.assertEqual(projects.validate(self.home, ""), str(self.home))
        self.assertEqual(list(self.home.iterdir()), [])
        with self.assertRaises(OSError):
            projects.toggle(self.home, "missing")
        self.assertEqual(list(self.home.iterdir()), [])

    def test_templates_and_explicit_extensions(self):
        folder = "Área/Pruebas"
        (self.home / folder).mkdir(parents=True)
        for kind, stem, output, fragment in [
            ("nota", "Reunión", "Reunión.md", "Próximo paso"),
            ("tareas", "Lecturas", "Lecturas.md", "- [ ]"),
            ("informe", "Revisión.txt", "Revisión.txt", "Resultados"),
            ("nota", "Resumen.MD", "Resumen.MD", "# Resumen"),
            ("texto", "Vacío", "Vacío.txt", ""),
            ("texto", "Notas.1.TXT", "Notas.1.TXT", ""),
        ]:
            with self.subTest(kind=kind, name=stem):
                entry = projects.create(str(self.home), folder, stem, kind)
                target = self.home / folder / output
                self.assertEqual(entry.path, folder + "/" + output)
                self.assertEqual(entry, catalog.resolve(self.home, entry.path))
                self.assertEqual(stat.S_IMODE(target.stat().st_mode), 0o600)
                if fragment:
                    self.assertIn(fragment, target.read_text())
                else:
                    self.assertEqual(target.read_bytes(), b"")
        self.assertFalse(self.store.exists())

    def test_markdown_title_is_literal(self):
        entry = projects.create(self.home, "", "![texto](ruta) <img>", "nota")
        content = (self.home / entry.path).read_text()
        self.assertNotIn("![texto](ruta)", content)
        self.assertNotIn("<img>", content)

    def test_only_allowed_extensions_and_kinds(self):
        for bad in ("foto.png", "orden.sh", "README.md.py", "con punto.", "ñ" * 127):
            with self.assertRaises(ValueError):
                projects.create(self.home, "", bad, "nota")
        with self.assertRaises(ValueError):
            projects.create(self.home, "", "texto", "otra")
        self.assertEqual(list(self.home.iterdir()), [])

    def test_project_layout_and_readme(self):
        name = "Primera entrega"
        readme = projects.new_project(self.home, name)
        dest = self.home / name
        self.assertEqual(readme.path, name + "/README.md")
        self.assertEqual(readme, catalog.resolve(self.home, readme.path))
        self.assertEqual(stat.S_IMODE(dest.stat().st_mode), 0o700)
        self.assertEqual({f.name for f in dest.iterdir()}, {"Documentos", "Recursos", "Entregas", "README.md"})
        text = (dest / "README.md").read_text()
        self.assertIn("# Primera entrega", text)
        self.assertIn("- [ ]", text)
        for directory in ("Documentos", "Recursos", "Entregas"):
            self.assertTrue((dest / directory).is_dir())
            self.assertEqual(stat.S_IMODE((dest / directory).stat().st_mode), 0o700)
            self.assertIn(directory, text)
        self.assertEqual(projects.pins(self.home), [])
        self.assertFalse(self.store.exists())

    def test_no_overwrites_or_merged_projects(self):
        old = self.home / "dato.md"
        old.write_text("original")
        for name in ("dato", "dato.md"):
            with self.assertRaises(ValueError):
                projects.create(self.home, "", name, "nota")
        with self.assertRaises(ValueError):
            projects.new_project(self.home, "dato.md")
        self.assertEqual(old.read_text(), "original")
        folder = self.home / "Trabajo"
        folder.mkdir()
        with self.assertRaises(ValueError):
            projects.new_project(self.home, "Trabajo")
        self.assertFalse(list(folder.iterdir()))
        self.assertEqual(set(self.home.iterdir()), {old, folder})

    def test_invalid_folders_and_names_are_rejected(self):
        for name in ("", " ", "dir ", " x", ".", "..", ".oculto", "../otros",
                     "/tmp", "a\\b", "a:b", "a/b", "a\0b", "a\nb", "a\u202eb", "a\u2028b",
                     "a\ufffdb", "ñ" * 128):
            with self.subTest(name=name):
                with self.assertRaises(ValueError):
                    projects.create(self.home, "", name, "nota")
                with self.assertRaises(ValueError):
                    projects.new_project(self.home, name)
                if name and name != "a/b":
                    with self.assertRaises(ValueError):
                        projects.validate(self.home, name)
        for name in ("a//b", "a/b/", "a/../b", "/a/b", "a/.hidden", "a/./b", "a/" * 32 + "b"):
            with self.assertRaises(ValueError):
                projects.create(self.home, name, "abc", "nota")
            with self.assertRaises(ValueError):
                projects.toggle(self.home, name)
        self.assertEqual(list(self.home.iterdir()), [])
        self.assertEqual(list(self.other.iterdir()), [])

    def test_simultaneous_writers_cannot_replace_the_first_file(self):
        def attempt(_):
            try:
                return projects.create(self.home, "", "Informe", "informe")
            except ValueError:
                return None

        with ThreadPoolExecutor(max_workers=5) as pool:
            results = list(pool.map(attempt, range(10)))
        self.assertEqual([item for item in results if item is not None],
                         [catalog.resolve(self.home, "Informe.md")])
        self.assertEqual(list(self.home.iterdir()), [self.home / "Informe.md"])

    def test_linked_parents_and_targets(self):
        linked = self.home / "redir"
        linked.symlink_to(self.other)
        target = self.other / "original"
        target.write_text("conservar")
        (self.home / "leeme.txt").symlink_to(target)
        for fn in (lambda: projects.validate(self.home, "redir"),
                   lambda: projects.toggle(self.home, "redir"),
                   lambda: projects.create(self.home, "redir", "leeme", "texto"),
                   lambda: projects.new_project(linked, "proyecto")):
            with self.assertRaises(OSError):
                fn()
        with self.assertRaises(ValueError):
            projects.create(self.home, "", "leeme", "texto")
        with self.assertRaises(ValueError):
            projects.new_project(self.home, "redir")
        self.assertTrue((self.home / "leeme.txt").is_symlink())
        self.assertEqual(target.read_text(), "conservar")
        self.assertEqual(list(self.other.iterdir()), [target])

    def test_failure_removes_only_empty_project_folders(self):
        with patch("projects.publish", side_effect=OSError(errno.ENOSPC, "disk")):
            with self.assertRaises(OSError):
                projects.new_project(self.home, "Vacío")
            self.assertEqual(list(self.home.iterdir()), [])
        def fail(*args):
            (self.home / "En curso/Recursos/conservar").write_text("ok")
            raise OSError(errno.ENOSPC, "disk")
        with patch("projects.publish", side_effect=fail):
            with self.assertRaises(OSError):
                projects.new_project(self.home, "En curso")
        self.assertEqual((self.home / "En curso/Recursos/conservar").read_text(), "ok")
        self.assertEqual(list((self.home / "En curso").iterdir()), [self.home / "En curso/Recursos"])

    def test_regular_write_failure_and_parent_swap(self):
        with patch("projects.os.fsync", side_effect=OSError(errno.ENOSPC, "disk")):
            with self.assertRaises(OSError):
                projects.create(self.home, "", "Nota", "nota")
        self.assertFalse(list(self.home.iterdir()))
        (self.home / "Antes").mkdir()
        def move(fd):
            (self.home / "Antes").rename(self.home / "Después")
            (self.home / "Antes").symlink_to(self.other)
        with patch("projects.os.fsync", side_effect=move):
            with self.assertRaises(OSError):
                projects.create(self.home, "Antes", "Nota", "nota")
        self.assertFalse(list((self.home / "Después").iterdir()))
        self.assertFalse(list(self.other.iterdir()))

    def test_pins_are_explicit_relative_private_and_ordered(self):
        target = "Área A/Documentos"
        (self.home / target).mkdir(parents=True)
        self.assertTrue(projects.toggle(self.home, target))
        self.assertTrue(projects.toggle(self.home, ""))
        self.assertEqual(projects.pins(self.home), [target, ""])
        self.assertNotIn(str(self.home), self.index.read_text())
        self.assertEqual(stat.S_IMODE(self.index.stat().st_mode), 0o600)
        self.assertEqual(stat.S_IMODE(self.store.stat().st_mode), 0o700)
        self.assertFalse(projects.toggle(self.home, target))
        self.assertEqual(projects.pins(self.home), [""])
        self.assertFalse(projects.toggle(self.home, ""))
        self.assertEqual(projects.pins(self.home), [])
        self.assertEqual(list(self.store.iterdir()), [self.index])
        self.assertEqual(catalog.scan(self.home, lambda: False), ([], False))

    def test_limit_and_stale_folder_pruning(self):
        folders = ["p" + str(i) for i in range(25)]
        for folder in folders:
            (self.home / folder).mkdir()
        for folder in folders[:24]:
            self.assertTrue(projects.toggle(self.home, folder))
        before = self.index.read_bytes()
        with self.assertRaises(ValueError):
            projects.toggle(self.home, folders[24])
        self.assertEqual(self.index.read_bytes(), before)
        (self.home / folders[0]).rmdir()
        (self.home / folders[0]).symlink_to(self.other)
        self.assertEqual(projects.pins(self.home), folders[1:24])
        self.assertEqual(self.index.read_bytes(), before)
        self.assertTrue(projects.toggle(self.home, folders[24]))
        self.assertEqual(projects.pins(self.home), folders[1:])

    def test_pins_reject_unknown_data_without_touching_siblings(self):
        self.store.mkdir(parents=True)
        other = self.store / "otro"
        other.write_bytes(b"keep")
        for data in (b"[]", b"{}", b"null", b"not-json", b"\xff", b"[" * 2000, b"x" * 270000,
                     json.dumps({"formato": "unknown", "carpetas": []}).encode(),
                     ('{"formato":"' + projects._MARKER + '","carpetas":[""],"carpetas":[]}').encode(),
                     json.dumps({"formato": projects._MARKER, "carpetas": ["../otros"]}).encode(),
                     json.dumps({"formato": projects._MARKER, "carpetas": ["", ""]}).encode(),
                     json.dumps({"formato": projects._MARKER, "carpetas": [1]}).encode()):
            self.index.write_bytes(data)
            self.assertEqual(projects.pins(self.home), [])
            with self.assertRaises(ValueError):
                projects.toggle(self.home, "")
            self.assertEqual(self.index.read_bytes(), data)
        self.assertEqual(other.read_bytes(), b"keep")

    def test_store_rejects_directory_links_fifo_and_file_links(self):
        alias = self.home / ".local"
        alias.symlink_to(self.other)
        self.assertEqual(projects.pins(self.home), [])
        with self.assertRaises(OSError):
            projects.toggle(self.home, "")
        self.assertEqual(list(self.other.iterdir()), [])
        alias.unlink()
        self.store.mkdir(parents=True)
        os.mkfifo(self.index)
        self.assertEqual(projects.pins(self.home), [])
        with self.assertRaises(ValueError):
            projects.toggle(self.home, "")
        self.index.unlink()
        outside = self.other / "pines.json"
        outside.write_text("private")
        self.index.symlink_to(outside)
        self.assertEqual(projects.pins(self.home), [])
        with self.assertRaises(ValueError):
            projects.toggle(self.home, "")
        self.assertTrue(self.index.is_symlink())
        self.assertEqual(outside.read_text(), "private")

    def test_concurrent_pin_updates(self):
        names = ["Carpeta " + str(i) for i in range(10)]
        for name in names:
            (self.home / name).mkdir()
        with ThreadPoolExecutor(max_workers=5) as pool:
            self.assertTrue(all(pool.map(lambda n: projects.toggle(self.home, n), names)))
        self.assertCountEqual(projects.pins(self.home), names)
        self.assertEqual(list(self.store.iterdir()), [self.index])

    def test_pin_write_error_preserves_current_list(self):
        projects.toggle(self.home, "")
        before = self.index.read_bytes()
        with patch("projects.os.replace", side_effect=OSError(errno.ENOSPC, "disk")):
            with self.assertRaises(OSError):
                projects.toggle(self.home, "")
        self.assertEqual(self.index.read_bytes(), before)
        self.assertEqual(projects.pins(self.home), [""])
        self.assertEqual(list(self.store.iterdir()), [self.index])

    def test_pin_lock_timeout_preserves_current_list(self):
        projects.toggle(self.home, "")
        before = self.index.read_bytes()
        with patch("projects.fcntl.flock", side_effect=BlockingIOError), \
                patch("projects.time.monotonic", side_effect=[0, 2]):
            with self.assertRaisesRegex(ValueError, "ocupada"):
                projects.toggle(self.home, "")
        self.assertEqual(self.index.read_bytes(), before)
        self.assertFalse(projects.toggle(self.home, ""))

    def test_replaced_pin_file_is_not_overwritten(self):
        projects.toggle(self.home, "")
        def swap(fd):
            self.index.rename(self.store / "copy")
            self.index.write_text("replacement")
        with patch("projects.os.fsync", side_effect=swap):
            with self.assertRaises(ValueError):
                projects.toggle(self.home, "")
        self.assertEqual(self.index.read_text(), "replacement")
        self.assertEqual(set(self.store.iterdir()), {self.index, self.store / "copy"})


if __name__ == "__main__":
    unittest.main()
