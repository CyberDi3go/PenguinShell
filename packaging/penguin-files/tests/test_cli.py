# SPDX-License-Identifier: GPL-3.0-or-later
import contextlib
import hashlib
import io
import json
import os
from pathlib import Path
import tempfile
import unittest
from unittest.mock import patch
import zipfile

import cli


class TerminalTests(unittest.TestCase):
    def setUp(self):
        folder = tempfile.TemporaryDirectory()
        self.addCleanup(folder.cleanup)
        self.home = Path(folder.name)
        env = patch.dict(os.environ, HOME=folder.name, TERM="xterm")
        env.start()
        self.addCleanup(env.stop)
        os.environ.pop("NO_COLOR", None)

    def put(self, name, data=b"contenido"):
        path = self.home / name
        path.parent.mkdir(parents=True, exist_ok=True)
        path.write_bytes(data)
        return path

    def execute(self, *args, status=0, tty=False):
        out, err = io.StringIO(), io.StringIO()
        out.isatty = lambda: tty
        with contextlib.redirect_stdout(out), contextlib.redirect_stderr(err):
            code = cli.main(list(args))
        self.assertEqual(status, code, (args, out.getvalue(), err.getvalue()))
        self.assertNotIn(str(self.home), err.getvalue())
        if status:
            self.assertEqual("", out.getvalue())
        return out.getvalue(), err.getvalue()

    def data(self, *args):
        out, error = self.execute("--json", *args, tty=True)
        self.assertEqual("", error)
        self.assertNotIn("\033", out)
        return json.loads(out)

    def test_default_help_does_not_read_home(self):
        with patch.object(cli.catalog, "scan", side_effect=AssertionError):
            for args in ([], ["-h"], ["--help"], ["ayuda"]):
                text, error = self.execute(*args)
                self.assertEqual("", error)
                self.assertIn("diferencias", text)
                self.assertIn("zip", text)
            self.assertEqual(self.data("ayuda")["ayuda"], text.strip())

    def test_sort_limit_and_unicode_query(self):
        first = self.put("a b/Informe técnico.txt", b"0123456789")
        second = self.put("Actual", b"1")
        os.utime(first, (100, 100))
        os.utime(second, (200, 200))
        recent = self.data("-n", "1", "recientes")
        self.assertEqual("Actual", recent["resultados"][0]["ruta"])
        self.assertEqual(2, recent["total"])
        self.assertTrue(recent["truncado"])
        self.assertEqual(10, self.data("grandes", "--limite", "1")["resultados"][0]["bytes"])
        match = self.data("buscar", "tecnico", "Informe")
        self.assertEqual(["a b/Informe técnico.txt"], [r["ruta"] for r in match["resultados"]])
        self.assertIn("Sin resultados", self.execute("buscar", "ausente")[0])

    def test_duplicates_skip_symlink_and_alias(self):
        data = self.put("uno")
        self.put("dos")
        self.put("tres", b"distintos")
        (self.home / "enlace").symlink_to(data)
        os.link(data, self.home / "otro")
        rows = self.data("duplicados")["resultados"]
        self.assertEqual(2, len(rows))
        self.assertTrue(all(x["copias"] == 2 and x["grupo"] == 1 for x in rows))
        self.assertIn("Grupo 1", self.execute("duplicados")[0])

    def test_preview_diff_and_extract(self):
        self.put("uno.txt", b"lunes\nmartes\n")
        self.put("dos.txt", b"lunes\nmiercoles\n")
        hits = self.data("texto", "MARTES")["resultados"]
        self.assertEqual(1, len(hits))
        self.assertEqual(2, hits[0]["linea"])
        self.assertIn("martes", self.data("ver", "uno.txt")["vista"])
        self.assertIn("línea 2", self.execute("texto", "martes")[0])
        diff = self.data("diferencias", "uno.txt", "dos.txt")["diferencias"]
        self.assertIn("-martes", diff)
        self.assertIn("+miercoles", diff)

    def test_sha_accepts_home_forms_and_keeps_cwd(self):
        data = b"abc"
        absolute = self.put("Mis cosas/1", data)
        cwd = Path.cwd()
        with contextlib.chdir(self.home), patch.object(cli.catalog, "scan", side_effect=AssertionError):
            for path in ("Mis cosas/1", "~/Mis cosas/1", "./Mis cosas/1", str(absolute)):
                sha = self.data("sha256", path)
                self.assertEqual(hashlib.sha256(data).hexdigest(), sha["sha256"])
                self.assertEqual("Mis cosas/1", sha["ruta"])
                self.assertNotIn(str(self.home), str(sha))
        self.assertEqual(cwd, Path.cwd())

    def test_zip_project_path_respects_cwd(self):
        self.put("nota.txt", b"privado")
        project = self.put("Trabajo/nota.txt", b"prueba").parent
        with contextlib.chdir(project):
            name = self.data("zip", "./nota.txt")["ruta"]
            with zipfile.ZipFile(self.home / name) as archive:
                self.assertEqual(["Trabajo/nota.txt"], archive.namelist())
                self.assertEqual(archive.read("Trabajo/nota.txt"), b"prueba")
        with contextlib.chdir(self.home.parent):
            self.execute("zip", "./nota.txt", status=2)

    def test_zip_selection_is_exact_and_unique(self):
        self.put("a b.txt")
        self.put("debian/uno.md", b"un texto")
        self.put(".oculto")
        info = self.data("zip", "debian/uno.md", "a b.txt", "~/a b.txt")
        self.assertEqual(2, info["archivos"])
        with zipfile.ZipFile(self.home / info["ruta"]) as archive:
            self.assertEqual({"debian/uno.md", "a b.txt"}, set(archive.namelist()))
            self.assertEqual(b"un texto", archive.read("debian/uno.md"))

    def test_escaped_dash_names_and_metacharacters(self):
        name = "--json"
        data = b"abc"
        self.put(name, data)
        self.assertEqual(hashlib.sha256(data).hexdigest() + "  --json\n", self.execute("sha256", "--", name)[0])
        odd = "datos;$(sin ejecutar)'"
        self.put(odd, data)
        self.assertEqual(odd, self.data("sha256", odd)["ruta"])

    def test_failures_show_no_path_or_control_characters(self):
        outside = str(self.home) + "-extra/privado"
        self.put(".privado")
        (self.home / "enlaceprivado").symlink_to(self.home / ".privado")
        for path, code in ((outside, 2), ("../privado", 2), ("\033privado", 2), ("\u202eprivado", 2),
                           (".privado", 1), ("enlaceprivado", 1), ("privado", 1)):
            _, err = self.execute("--json", "ver", path, status=code)
            self.assertNotIn("privado", err)
            self.assertEqual(code, json.loads(err)["codigo"])

    def test_no_terminal_escape_from_content(self):
        self.put("a", "Normal\x1b[2J\u202eDenegado".encode())
        out, _ = self.execute("ver", "a")
        self.assertIn("Normal", out)
        self.assertNotIn("\x1b", out)
        self.assertNotIn("\u202e", out)

    def test_color_only_when_wanted(self):
        self.put("a")
        self.assertNotIn("\033", self.execute("recientes")[0])
        self.assertIn("\033", self.execute("recientes", tty=True)[0])
        with patch.dict(os.environ, NO_COLOR="1"):
            self.assertNotIn("\033", self.execute("recientes", tty=True)[0])

    def test_invalid_queries_and_numbers(self):
        for args in (["buscar"], ["texto", ""], ["ver", "uno", "dos"], ["zip"], ["otro"],
                     ["recientes", "extra"], ["-n", "301", "grandes"], ["-n", "0", "buscar", "x"],
                     ["--limite", "-1", "recientes"], ["texto", "x"*513], ["--unknown"]):
            self.execute(*args, status=2)
        for path in ("/", "relativa", "/./", "/carpeta/../otra"):
            with patch.dict(os.environ, HOME=path):
                self.execute("recientes", status=2)
        _, err = self.execute("--desconocido", "--json", status=2)
        self.assertEqual(2, json.loads(err)["codigo"])

    def test_incomplete_listing_and_cancellation(self):
        with patch.object(cli.catalog, "scan", return_value=([], True)):
            self.assertTrue(self.data("recientes")["parcial"])
            self.assertIn("parcial", self.execute("recientes")[1])
        for exc in (KeyboardInterrupt(), InterruptedError()):
            with patch.object(cli.catalog, "scan", side_effect=exc):
                self.execute("recientes", status=130)

    def test_revision_roundtrip_and_integrity(self):
        source = self.put("Mi proyecto/versión.md", b"primera\n")
        before = source.read_bytes()
        with contextlib.chdir(source.parent):
            saved = self.data("guardar", "./versión.md")
        token = saved["id"]
        self.assertRegex(token, "^[a-f0-9]{16}$")
        self.assertEqual("Mi proyecto/versión.md", saved["ruta"])
        self.assertEqual(len(before), saved["bytes"])
        self.assertEqual(hashlib.sha256(before).hexdigest(), saved["sha256"])
        self.assertEqual(saved["sha256"], self.data("verificar", token.upper())["sha256"])
        self.assertIn(token, self.execute("versiones")[0])
        source.write_bytes(b"segunda\n")
        diff = self.data("cambios", token)["diferencias"]
        self.assertIn("-primera", diff)
        self.assertIn("+segunda", diff)
        first = self.data("recuperar", token)["ruta"]
        second = self.data("recuperar", token)["ruta"]
        self.assertNotEqual(first, second)
        for copy in (first, second):
            self.assertEqual(before, (self.home / copy).read_bytes())
        self.assertEqual(b"segunda\n", source.read_bytes())

    def test_deleted_document_still_has_filtered_history(self):
        source = self.put("informe.txt")
        one = self.data("guardar", source.name)
        source.unlink()
        self.data("guardar", self.put("otro.md").name)
        listing = self.data("-n", "1", "versiones")
        self.assertTrue(listing["truncado"])
        self.assertEqual(2, listing["total"])
        self.assertEqual(1, len(listing["resultados"]))
        subset = self.data("versiones", str(source))
        self.assertFalse(subset["truncado"])
        self.assertEqual([one["id"]], [i["id"] for i in subset["resultados"]])
        self.execute("cambios", one["id"], status=1)
        copy = self.data("recuperar", one["id"])["ruta"]
        self.assertEqual(b"contenido", (self.home / copy).read_bytes())
        self.assertFalse(source.exists())

    def test_version_refuses_modified_copy_without_publishing(self):
        name = self.put("prueba.md").name
        token = self.data("guardar", name)["id"]
        stored = next(self.home.rglob(token + ".rev"))
        with stored.open("r+b") as output:
            output.seek(-1, os.SEEK_END)
            output.write(b"!")
        for cmd in ("verificar", "recuperar", "cambios"):
            _, err = self.execute("--json", cmd, token, status=1)
            self.assertEqual(1, json.loads(err)["codigo"])
        self.assertEqual([name], [p.name for p in self.home.iterdir() if not p.name.startswith(".")])

    def test_project_and_templates_do_not_overwrite(self):
        folder = "Trabajo de clase"
        result = self.data("proyecto", folder)
        self.assertEqual(folder, result["ruta"])
        self.assertEqual(folder + "/README.md", result["documento"])
        self.assertTrue((self.home / result["documento"]).is_file())
        self.execute("proyecto", folder, status=1)
        self.assertFalse(self.data("proyectos")["resultados"])
        with contextlib.chdir(self.home / folder):
            for kind, filename, expected in (("tareas", "tareas", "tareas.md"),
                                            ("informe", "revisión.md", "revisión.md"),
                                            ("nota", "resumen.txt", "resumen.txt"),
                                            ("texto", "borrador", "borrador.txt")):
                item = self.data("nuevo", kind, "./Documentos/" + filename)
                self.assertEqual(kind, item["tipo"])
                self.assertEqual(folder + "/Documentos/" + expected, item["ruta"])
                path = self.home / item["ruta"]
                self.assertEqual(kind == "texto", path.stat().st_size == 0)
                path.write_bytes(b"conservar")
                self.execute("nuevo", kind, item["ruta"], status=1)
                self.assertEqual(path.read_bytes(), b"conservar")
        self.execute("nuevo", "texto", "tarea.docx", status=1)
        self.assertFalse((self.home / "tarea.docx").exists())

    def test_pins_support_current_home_and_absolute_paths(self):
        folder = "Diseño y pruebas"
        path = self.home / folder
        path.mkdir()
        with contextlib.chdir(path):
            self.assertTrue(self.data("fijar", ".")["fijada"])
        self.assertTrue(self.data("fijar", "~/")["fijada"])
        self.assertTrue(self.data("proyectos", "-n", "1")["truncado"])
        self.assertEqual({folder, ""}, {row["ruta"] for row in self.data("proyectos")["resultados"]})
        self.assertIn("~/" + folder, self.execute("proyectos")[0])
        self.assertFalse(self.data("fijar", str(path) + "/")["fijada"])
        self.assertFalse(self.data("fijar", str(self.home))["fijada"])
        self.assertEqual(0, self.data("proyectos")["total"])

    def test_invalid_workspace_commands_change_nothing(self):
        for args in (["nuevo", "codigo", "archivo"], ["nuevo", "texto", "../archivo"],
                     ["proyecto", "otra/carpeta"], ["fijar", ".."], ["fijar", "/"],
                     ["guardar"], ["versiones", "uno", "dos"], ["versiones", "../oculto"],
                     ["verificar", "xxx"], ["cambios", "../dato"], ["recuperar", "0" * 17],
                     ["proyecto", "archivo\x1b[2J"], ["-n", "2", "guardar", "archivo"]):
            self.execute(*args, status=2)
        self.assertFalse(list(self.home.iterdir()))

    def test_human_versions_help_and_no_file_scan(self):
        self.put("nota.md", b"texto")
        with patch.object(cli.catalog, "scan", side_effect=AssertionError):
            self.assertIn("recuperar ID", self.execute("--help")[0])
            self.assertIn("sin cifrar", self.execute("guardar", "nota.md")[0])
            token = self.data("versiones")["resultados"][0]["id"]
            self.assertIn("SHA-256", self.execute("verificar", token)[0])
            self.assertIn("Copia recuperada", self.execute("recuperar", token)[0])
            self.assertIn("Proyecto creado", self.execute("proyecto", "Prueba")[0])
            self.assertIn("Documento creado", self.execute("nuevo", "nota", "Prueba/Nota")[0])

    def test_paginated_history_after_three_hundred(self):
        copies = [cli.history.Revision(token=f"{i:016x}", path="P.md", size=0,
                                       sha256=hashlib.sha256(b"").hexdigest(), created=500 - i)
                  for i in range(305)]
        with patch.object(cli.history, "revisions", return_value=copies):
            self.assertIn("--pagina 2", self.execute("versiones", "-n", "300")[0])
            last = self.data("--pagina", "2", "versiones", "-n", "300")
            self.assertEqual(2, last["pagina"])
            self.assertEqual(2, last["paginas"])
            self.assertEqual(305, last["total"])
            self.assertEqual([x.token for x in copies[300:]], [row["id"] for row in last["resultados"]])
            self.assertIn("fuera de rango", self.execute("versiones", "--pagina", "99")[0])

    def test_page_boundary_preserves_duplicate_group_ids(self):
        for n in range(6):
            self.put(f"copia{n}", b"dato" if n < 3 else b"documento")
        for cmd in (["duplicados"], ["buscar", "copia"], ["grandes"], ["recientes"], ["texto", "d"]):
            complete = self.data(*cmd)["resultados"]
            pages = [self.data(*cmd, "--pagina", str(i), "-n", "2")["resultados"] for i in range(1, 4)]
            self.assertEqual(6, len(complete))
            self.assertEqual(complete, pages[0] + pages[1] + pages[2])
        for args in (["ver", "copia0", "--pagina", "1"], ["recientes", "--pagina"],
                     ["recientes", "--pagina", "0"], ["recientes", "--pagina", "-1"],
                     ["proyecto", "ejemplo", "--pagina", "1"]):
            self.execute(*args, status=2)
        self.assertFalse((self.home / "ejemplo").exists())


if __name__ == "__main__":
    unittest.main()
