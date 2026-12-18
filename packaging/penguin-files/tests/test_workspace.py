# SPDX-License-Identifier: GPL-3.0-or-later
"""Headless desktop integration with real folders and revisions, simulated Xfce apps."""
import hashlib
import os
import subprocess
import tempfile
import threading
import unittest
from pathlib import Path
from unittest.mock import patch

import catalog
import explorer
import history
import projects
import workspace


class WorkspaceTests(unittest.TestCase):
    def setUp(self):
        temp = tempfile.TemporaryDirectory()
        self.addCleanup(temp.cleanup)
        self.home = Path(temp.name) / "user"
        self.home.mkdir()
        self.enterContext(patch.dict(os.environ, {"HOME": str(self.home)}))
        self.popen = self.enterContext(patch("explorer.subprocess.Popen"))
        self.popen.return_value.poll.return_value = 0
        self.original = self.put("Curso/Plan.md", "antes\nfin\n")
        self.nested = self.put("Curso/Temas/Guía.txt", "antes\nfin\n")
        self.neighbor = self.put("Curso largo/Plan.md", "antes\nfin\n")
        self.other = self.put("Otro.txt", "otro\n")

    def put(self, rel, text):
        item = self.home / rel
        item.parent.mkdir(parents=True, exist_ok=True)
        item.write_text(text, encoding="utf-8")
        return rel

    def start(self, initial=""):
        self.a = explorer.Explorer(str(self.home), initial)
        self.addCleanup(self.close)
        self.d = self.a.desk
        self.finish()

    def close(self):
        self.a.close()
        if self.a.thread is not None:
            self.a.thread.join(3)
            self.assertFalse(self.a.thread.is_alive())

    def finish(self):
        # A worker may schedule a second one (create -> reload, startup -> home).
        for _ in range(5):
            if not self.a.busy:
                return
            worker = self.a.thread
            worker.join(3)
            self.assertFalse(worker.is_alive(), "The file worker did not finish")
            self.a.tick()
        self.assertFalse(self.a.busy, "Unexpected chain of UI callbacks")

    def key(self, key, ctrl=False, shift=False, text=""):
        self.a.key(key, text, ctrl, shift)

    def act(self, command):
        self.a.action_for("desk." + command)

    def paths(self):
        return [r.entry.path for r in self.a.rows]

    def inspect(self, path):
        self.a.action_for("file:" + str(self.paths().index(path)))
        self.finish()
        self.assertEqual(self.a.page, "detail")
        self.assertEqual(self.a.subject.path, path)

    def revisions(self):
        return history.revisions(self.home, lambda: False)

    def snapshot(self, path):
        return history.snapshot(self.home, catalog.resolve(self.home, path), lambda: False)

    def choose(self, path):
        self.assertEqual(self.a.page, "desk.home")
        self.key("Home")
        for _ in range(self.d.folders.index(path)):
            self.key("Down")
        self.assertEqual(self.d.folders[self.d.index], path)

    def test_inventory_startup_and_keyboard_refresh(self):
        self.put("Obra/Parte/Sección/Índice.txt", "texto")
        self.start("--proyectos")
        self.assertEqual(self.a.page, "desk.home")
        self.assertEqual(self.d.pins, [])
        self.assertEqual(self.d.folders[0], "")
        self.assertEqual(len(set(self.d.folders)), len(self.d.folders))
        self.assertIn("Obra", self.d.folders)
        self.assertIn("Obra/Parte/Sección", self.d.folders)
        self.assertGreaterEqual(self.d.available, 0)
        self.assertFalse((self.home / ".local").exists())
        self.a.showing = 2
        self.key("End")
        self.assertEqual(self.d.index, len(self.d.folders) - 1)
        self.assertEqual(self.d.offset, len(self.d.folders) - 2)
        self.key("Page_Up")
        self.assertEqual(self.d.index, len(self.d.folders) - 3)
        self.key("Home")
        self.assertEqual((self.d.index, self.d.offset), (0, 0))
        self.put("Otra/Prueba.txt", "nuevo")
        self.key("F5")
        self.finish()
        self.assertIn("Otra", self.d.folders)
        self.key("Escape")
        self.assertIn("Otra/Prueba.txt", self.paths())
        self.popen.assert_not_called()

    def test_scope_applies_to_all_search_modes_and_clears(self):
        self.start()
        self.a.paste("otro")
        self.key("p", ctrl=True)
        self.finish()
        self.choose("Curso")
        self.key("Return")
        self.assertEqual(self.a.page, "list")
        self.assertEqual(self.a.scope, "Curso")
        self.assertEqual(self.a.queries, [""] * 4)
        self.assertIsNone(self.a.pending)
        for mode, query, wanted in [
            ("1", "guia", [self.nested]),
            ("2", "", [self.original, self.nested]),
            ("3", "antes", [self.original, self.nested]),
            ("4", "", [self.original, self.nested]),
        ]:
            with self.subTest(mode=mode):
                self.key(mode, ctrl=True)
                if query:
                    self.a.paste(query)
                self.a.action_for("go")
                self.finish()
                self.assertCountEqual(self.paths(), wanted)
        self.act("clear")
        self.assertEqual((self.a.scope, self.a.mode, self.a.query), ("", 0, ""))
        self.assertCountEqual(self.paths(), [self.original, self.nested, self.neighbor, self.other])

    def test_favorites_follow_selection_and_share_storage_across_views(self):
        self.start("--proyectos")
        self.choose("Curso/Temas")
        self.key("space")
        self.finish()
        self.assertEqual(self.d.pins, ["Curso/Temas"])
        self.assertEqual(self.d.index, 0)
        self.key("Return")
        self.assertEqual(self.paths(), [self.nested])
        self.act("pin")
        self.finish()
        self.assertEqual(projects.pins(self.home), [])
        self.inspect(self.nested)
        self.act("pin")
        self.finish()
        self.assertEqual(self.a.page, "detail")
        self.assertEqual(projects.pins(self.home), ["Curso/Temas"])
        self.key("Escape")
        self.act("home")
        self.finish()
        self.assertEqual(self.d.folders[0], "Curso/Temas")
        self.act("pin:0")
        self.finish()
        self.assertEqual(self.d.pins, [])
        self.assertEqual(self.d.folders[self.d.index], "Curso/Temas")
        self.popen.assert_not_called()

    def test_create_project_and_document_by_keyboard(self):
        self.start("--proyectos")
        self.key("n", ctrl=True, shift=True)
        self.assertEqual((self.a.page, self.d.form_kind), ("desk.new", "proyecto"))
        self.a.paste("Nuevo curso")
        self.key("Tab")
        self.assertEqual(self.d.form_kind, "proyecto")
        self.key("KP_Enter")
        self.finish()
        readme = "Nuevo curso/README.md"
        self.assertEqual(self.paths(), [readme])
        self.assertEqual(self.a.scope, "Nuevo curso")
        self.assertEqual(self.popen.call_args.args[0], ["/usr/bin/mousepad", str(self.home / readme)])
        self.assertEqual(self.d.pins, [])
        for sub in ("Documentos", "Recursos", "Entregas"):
            self.assertTrue((self.home / "Nuevo curso" / sub).is_dir())
        self.key("n", ctrl=True)
        self.assertEqual((self.d.folder, self.d.form_kind), ("Nuevo curso", "nota"))
        self.key("Tab", shift=True)
        self.assertEqual(self.d.form_kind, "texto")
        self.key("Tab")
        self.key("Tab")
        self.assertEqual(self.d.form_kind, "tareas")
        self.a.paste("Borrador")
        self.key("a", ctrl=True)
        self.a.paste("Lsta!")
        self.key("Home")
        self.key("Right")
        self.key("i", text="i")
        self.key("End")
        self.key("Left")
        self.key("Delete")
        self.assertEqual(self.d.name, "Lista")
        self.key("Return")
        self.finish()
        created = "Nuevo curso/Lista.md"
        self.assertCountEqual(self.paths(), [readme, created])
        self.assertIn("- [ ]", (self.home / created).read_text())
        self.assertEqual(self.popen.call_count, 2)
        self.assertEqual(self.popen.call_args.args[0], ["/usr/bin/mousepad", str(self.home / created)])
        self.assertEqual(self.revisions(), [])

    def test_create_in_highlighted_folder_not_previous_filter(self):
        self.start("--proyectos")
        self.choose("Curso largo")
        self.key("Return")
        self.assertEqual(self.a.scope, "Curso largo")
        self.key("p", ctrl=True)
        self.finish()
        self.choose("Curso/Temas")
        self.key("n", ctrl=True)
        self.assertEqual(self.d.folder, "Curso/Temas")
        self.a.paste("Notas")
        self.key("Return")
        self.finish()
        created = "Curso/Temas/Notas.md"
        self.assertEqual(self.a.scope, "Curso/Temas")
        self.assertCountEqual(self.paths(), [self.nested, created])
        self.assertFalse((self.home / "Curso largo/Notas.md").exists())
        self.assertEqual(self.popen.call_args.args[0], ["/usr/bin/mousepad", str(self.home / created)])

    def test_cancel_form_invalid_inputs_and_existing_document(self):
        self.start("--proyectos")
        self.act("new")
        for value in ("../nuevo", "/ruta", "sub\\carpeta", "a\x00b", "a\u202eb", "x\ny", "ñ"*100):
            self.a.paste(value)
            self.assertEqual(self.d.name, "")
            self.assertTrue(self.a.notification)
        for value in ("", " nombre", ".oculto", "orden.sh", "Otro.txt"):
            self.act("erase")
            self.a.paste(value)
            self.act("submit")
            self.finish()
            self.assertEqual(self.a.page, "desk.new")
            self.assertTrue(self.a.notification)
        self.key("a", ctrl=True)
        self.key("BackSpace")
        self.assertEqual(self.d.name, "")
        self.a.paste("Sin guardar")
        self.key("Escape")
        self.assertEqual(self.a.page, "desk.home")
        self.assertEqual((self.home / self.other).read_text(), "otro\n")
        self.assertFalse((self.home / "Sin guardar.md").exists())
        self.popen.assert_not_called()

    def test_create_once_and_never_launch_a_replaced_document(self):
        self.start()
        self.act("new")
        self.a.paste("Agenda")
        self.act("submit")
        self.act("submit")
        self.a.thread.join(3)
        self.assertFalse(self.a.thread.is_alive())
        original = self.home / "Agenda.md"
        original.rename(self.home / "Agenda original.md")
        original.write_text("Contenido ajeno")
        self.finish()
        self.assertIn("Agenda original.md", self.paths())
        self.assertIn("Agenda.md", self.paths())
        self.assertEqual(original.read_text(), "Contenido ajeno")
        self.popen.assert_not_called()

    def test_pointer_selects_once_and_cross_page_events_cannot_confirm(self):
        self.start()
        self.inspect(self.original)
        self.a.hits = [("desk.edit", 0, 0, 40, 40)]
        self.a.pointer("down", 10, 10)
        self.a.pointer("up", 10, 10)
        self.assertEqual(self.a.page, "desk.save")
        self.assertFalse(self.a.hits)
        self.a.hits = [("desk.confirm", 0, 0, 40, 40)]
        self.a.pointer("up", 10, 10)
        self.assertFalse(self.a.busy)
        self.a.pointer("down", 10, 10)
        self.key("Escape")
        self.finish()
        self.a.pointer("up", 10, 10)
        self.assertEqual(self.a.page, "detail")
        self.assertEqual(self.revisions(), [])
        self.popen.assert_not_called()

    def test_bad_indices_and_out_of_context_actions_do_nothing(self):
        self.start("--proyectos")
        for name in ("submit", "confirm", "save", "folder:-1", "pin:xyz", "launch:999", "folder:"):
            self.act(name)
        self.assertFalse(self.a.busy)
        self.assertEqual(self.a.page, "desk.home")
        self.key("h", ctrl=True)
        self.finish()
        for name in ("rev:-1", "rev:0", "rev:none", "confirm", "restore"):
            self.act(name)
        self.key("Return")
        self.assertEqual(self.a.page, "desk.history")
        self.assertFalse(self.a.busy)
        self.key("Escape")
        self.assertEqual(self.a.page, "desk.home")
        self.assertFalse((self.home / ".local").exists())
        self.popen.assert_not_called()

    def test_open_selected_folder_uses_separate_xfce_arguments(self):
        self.start("--proyectos")
        self.choose("Curso largo")
        self.key("t", ctrl=True)
        self.finish()
        path = str(self.home / "Curso largo")
        self.assertEqual([c.args[0] for c in self.popen.call_args_list], [
            ["/usr/bin/thunar", path],
            ["/usr/bin/xfce4-terminal", "--disable-server", "--working-directory=" + path],
        ])
        for call in self.popen.call_args_list:
            self.assertFalse(call.kwargs.get("shell"))
            self.assertTrue(call.kwargs["close_fds"])
            for stream in ("stdin", "stdout", "stderr"):
                self.assertEqual(call.kwargs[stream], subprocess.DEVNULL)

    def test_removed_folder_replaced_by_link_cannot_be_launched_or_pinned(self):
        self.start("--proyectos")
        self.choose("Curso")
        (self.home / "Curso").rename(self.home / "Otra")
        (self.home / "Curso").symlink_to(self.home / "Otra")
        for key in ("t", "space"):
            self.key(key, ctrl=(key == "t"))
            self.finish()
            self.assertTrue(self.a.notification)
            self.assertNotIn(str(self.home), self.a.notification)
        self.assertEqual(projects.pins(self.home), [])
        self.popen.assert_not_called()

    def test_existing_documents_require_explicit_confirmation(self):
        self.start()
        self.inspect(self.original)
        for shortcut, edit in (("s", False), ("e", True)):
            self.key(shortcut, ctrl=True)
            self.assertEqual(self.a.page, "desk.save")
            self.assertEqual(self.d.pending_edit, edit)
            self.a.action_for("confirm")  # Stale ZIP event, never a document confirmation.
            self.act("submit")
            self.assertFalse(self.a.busy)
            self.key("Escape")
            self.finish()
            self.assertEqual(self.a.page, "detail")
            self.assertEqual(self.a.subject.path, self.original)
        self.assertFalse((self.home / ".local").exists())
        self.popen.assert_not_called()

    def test_editor_starts_after_verified_snapshot_and_recovery_preserves_edits(self):
        self.start()
        self.inspect(self.original)
        self.key("h")
        self.finish()
        self.assertEqual(self.a.page, "hash")
        self.key("e", ctrl=True)
        self.popen.assert_not_called()
        target = self.home / self.original
        old = target.read_bytes()
        digest = hashlib.sha256(old).hexdigest()

        def editor(args, **kwargs):
            self.assertEqual(args, ["/usr/bin/mousepad", str(target)])
            revision, = self.revisions()
            self.assertEqual(revision.path, self.original)
            self.assertEqual(history.check(self.home, revision.token, lambda: False), digest)
            target.write_text("ahora\nfin\n")
            return self.popen.return_value

        self.popen.side_effect = editor
        self.key("Return")
        self.finish()
        self.assertEqual(self.a.page, "list")
        self.assertEqual(self.popen.call_count, 1)
        self.key("F5")
        self.finish()
        self.inspect(self.original)
        self.key("h", ctrl=True)
        self.finish()
        self.assertEqual(self.d.filter_path, self.original)
        self.assertEqual(len(self.d.revisions), 1)
        self.key("Return")
        self.assertFalse(self.d.check_ok)
        self.key("v")
        self.finish()
        self.assertTrue(self.d.check_ok)
        self.key("d")
        self.finish()
        self.assertEqual(self.a.page, "desk.diff")
        self.assertIn("-antes", self.a.body)
        self.assertIn("+ahora", self.a.body)
        self.key("Right")
        self.assertGreater(self.a.horizontal, 0)
        self.key("Left")
        self.assertEqual(self.a.horizontal, 0)
        self.a.showing = 2
        self.key("End")
        self.assertGreater(self.a.detail_top, 0)
        self.key("Home")
        self.assertEqual(self.a.detail_top, 0)
        self.key("Escape")
        self.assertEqual(self.a.page, "desk.revision")
        collision = self.put("Recuperado-Plan.md", "ya existía")
        self.key("r")
        self.finish()
        self.assertEqual(self.a.page, "desk.result")
        copy = self.d.result
        self.assertNotEqual(copy, collision)
        self.assertEqual((self.home / copy).read_bytes(), old)
        self.assertEqual((self.home / collision).read_text(), "ya existía")
        self.assertEqual(target.read_text(), "ahora\nfin\n")
        self.key("Return")
        self.finish()
        self.assertEqual(self.a.page, "list")
        self.assertEqual(self.a.scope, "")
        self.assertIn(copy, self.paths())
        self.assertIn(self.original, self.paths())
        self.assertEqual(len(self.revisions()), 1)
        self.assertEqual(self.popen.call_count, 1)

    def test_manual_snapshot_and_history_navigation(self):
        other = self.snapshot(self.other)
        old = self.snapshot(self.original)
        self.start()
        self.inspect(self.original)
        self.key("s", ctrl=True)
        self.act("confirm")
        self.finish()
        self.assertEqual(self.a.page, "desk.revision")
        self.assertTrue(self.d.check_ok)
        new = self.d.revision
        self.assertNotEqual(new.token, old.token)
        self.assertEqual(new.sha256, old.sha256)
        self.key("BackSpace")
        self.finish()
        self.assertEqual(self.a.page, "desk.history")
        self.assertCountEqual(self.d.revisions, [new, old])
        self.act("global")
        self.finish()
        self.assertIsNone(self.d.filter_path)
        self.assertCountEqual(self.d.revisions, [new, old, other])
        self.key("End")
        self.key("KP_Enter")
        self.assertEqual(self.d.revision, self.d.revisions[-1])
        self.key("Escape")
        self.key("Escape")
        self.finish()
        self.assertEqual(self.a.page, "detail")
        self.assertEqual(self.a.subject.path, self.original)
        self.popen.assert_not_called()

    def test_bad_revision_refuses_verification_diff_and_recovery(self):
        rev = self.snapshot(self.original)
        self.start("--versiones")
        self.assertEqual(self.a.page, "desk.history")
        self.key("Return")
        self.assertEqual(self.a.page, "desk.revision")
        self.key("v")
        self.finish()
        self.assertTrue(self.d.check_ok)
        file = next(self.home.rglob(rev.token + ".rev"))
        with file.open("r+b") as output:
            output.seek(-1, os.SEEK_END)
            output.write(b"!")
        for key in ("d", "r", "v"):
            self.key(key)
            self.finish()
            self.assertFalse(self.d.check_ok)
            self.assertEqual(self.a.page, "desk.revision")
            self.assertIn("SHA-256", self.a.notification)
        self.assertEqual((self.home / self.original).read_text(), "antes\nfin\n")
        self.assertFalse(list(self.home.glob("Recuperado-*")))
        self.assertFalse(list(self.home.rglob(".*.part")))
        self.popen.assert_not_called()

    def test_missing_original_can_still_be_recovered(self):
        self.snapshot(self.original)
        (self.home / self.original).unlink()
        self.start("--versiones")
        self.key("Return")
        self.act("changes")
        self.finish()
        self.assertEqual(self.a.page, "desk.revision")
        self.assertTrue(self.a.notification)
        self.act("restore")
        self.finish()
        self.assertEqual(self.a.page, "desk.result")
        self.assertEqual((self.home / self.d.result).read_text(), "antes\nfin\n")
        self.assertFalse((self.home / self.original).exists())
        self.popen.assert_not_called()

    def test_changed_original_never_silently_opens_or_saves(self):
        self.start()
        self.inspect(self.original)
        self.key("e", ctrl=True)
        target = self.home / self.original
        target.write_text("cambio no revisado")
        self.key("Return")
        self.finish()
        self.assertEqual(self.a.page, "desk.save")
        self.assertTrue(self.a.notification)
        self.assertNotIn(str(target), self.a.notification)
        self.assertEqual(target.read_text(), "cambio no revisado")
        self.assertEqual(self.revisions(), [])
        self.popen.assert_not_called()

    def test_editor_rejects_binary_invalid_or_large_documents(self):
        bad = {
            "Oculto.txt": b"a" * (65 << 10) + b"\0",
            "Control.txt": b"hola\x1b",
            "Codificacion.txt": b"\xff",
            "Largo.txt": b"A" * ((2 << 20) + 1),
        }
        for name, data in bad.items():
            (self.home / name).write_bytes(data)
        self.start()
        for name in bad:
            with self.subTest(path=name):
                self.inspect(name)
                self.act("edit")
                self.act("confirm")
                self.finish()
                self.assertEqual(self.a.page, "desk.save")
                self.assertTrue(self.a.notification)
                self.key("Escape")
                self.finish()
                self.key("Escape")
        self.assertEqual(self.revisions(), [])
        self.popen.assert_not_called()

    def test_editor_unavailable_retains_snapshot(self):
        self.popen.side_effect = FileNotFoundError("unavailable")
        self.start()
        self.inspect(self.original)
        self.act("edit")
        self.act("confirm")
        self.finish()
        self.assertEqual(self.a.page, "list")
        self.assertIn("Versión guardada", self.a.notification)
        self.assertEqual([x.path for x in self.revisions()], [self.original])
        self.assertEqual((self.home / self.original).read_text(), "antes\nfin\n")

    def test_hide_blocks_clipboard_pointer_and_keyboard_actions(self):
        self.start("--proyectos")
        self.act("new")
        self.a.paste("Solo borrador")
        self.a.hits = [("desk.submit", 0, 0, 100, 100)]
        self.a.pointer("down", 10, 10)
        self.key("F8")
        self.assertTrue(self.a.hidden)
        self.assertIsNone(self.a.drag)
        self.assertFalse(self.a.hits)
        self.assertFalse(self.a.can_paste())
        self.a.paste(" no pegar")
        self.key("BackSpace")
        self.act("submit")
        self.assertFalse(self.a.busy)
        self.assertEqual(self.d.name, "Solo borrador")
        self.key("Return")
        self.assertFalse(self.a.hidden)
        self.a.pointer("up", 10, 10)
        self.assertEqual(self.a.page, "desk.new")
        self.assertFalse(self.a.busy)
        self.assertFalse((self.home / "Solo borrador.md").exists())
        self.popen.assert_not_called()

    def test_cover_before_save_callback_prevents_editor(self):
        self.start()
        self.inspect(self.original)
        self.act("edit")
        self.act("confirm")
        # Commit completed but the UI has not yet handled the result.
        self.a.thread.join(3)
        self.assertFalse(self.a.thread.is_alive())
        self.assertTrue(self.a.busy)
        self.key("F8")
        self.finish()
        self.assertTrue(self.a.hidden)
        self.assertEqual([r.path for r in self.revisions()], [self.original])
        self.popen.assert_not_called()
        self.key("F8")
        self.assertFalse(self.a.hidden)
        self.popen.assert_not_called()

    def test_hide_while_launching_never_exposes_the_folder(self):
        self.start("--proyectos")
        self.choose("Curso")
        self.key("t", ctrl=True)
        self.assertTrue(self.a.busy)
        self.key("F8")
        self.finish()
        self.assertTrue(self.a.hidden)
        self.popen.assert_not_called()

    def test_cancel_after_validation_blocks_launch_but_not_next_request(self):
        self.start("--proyectos")
        self.choose("Curso/Temas")
        self.key("t", ctrl=True)
        self.a.thread.join(3)
        self.assertFalse(self.a.thread.is_alive())
        self.assertTrue(self.a.busy)
        self.key("Escape")
        self.finish()
        self.popen.assert_not_called()
        self.assertEqual(self.a.page, "desk.home")
        self.key("t", ctrl=True)
        self.finish()
        self.assertEqual(self.popen.call_count, 2)
        self.assertEqual(self.popen.call_args_list[0].args[0],
                         ["/usr/bin/thunar", str(self.home / "Curso/Temas")])

    def test_cancel_after_creation_keeps_committed_document_and_skips_editor(self):
        self.start()
        self.act("new")
        self.a.paste("Reunión")
        self.act("submit")
        self.a.thread.join(3)
        self.assertFalse(self.a.thread.is_alive())
        self.assertTrue((self.home / "Reunión.md").exists())
        self.a.action_for("stop")
        self.finish()
        self.assertIn("Reunión.md", self.paths())
        self.assertIn("Próximo paso", (self.home / "Reunión.md").read_text())
        self.popen.assert_not_called()

    def test_close_after_save_never_opens_editor(self):
        self.start()
        self.inspect(self.original)
        self.act("edit")
        self.act("confirm")
        self.a.thread.join(3)
        self.assertFalse(self.a.thread.is_alive())
        self.a.close()
        self.finish()
        self.assertTrue(self.a.closed)
        self.assertEqual([r.path for r in self.revisions()], [self.original])
        self.popen.assert_not_called()

    def test_cancel_during_snapshot_leaves_no_copy_or_editor(self):
        self.start()
        self.inspect(self.original)
        self.key("e", ctrl=True)
        inside = threading.Event()
        resume = threading.Event()
        commit = history._commit

        def paused(*args, **kwargs):
            inside.set()
            if not resume.wait(3):
                raise TimeoutError("Test did not release its worker")
            return commit(*args, **kwargs)

        with patch("history._commit", side_effect=paused):
            self.key("Return")
            try:
                self.assertTrue(inside.wait(3))
                self.assertTrue(self.a.busy)
                self.key("Escape")
                self.assertTrue(self.a.cancel.is_set())
            finally:
                resume.set()
            self.finish()
        self.assertEqual(self.a.page, "desk.save")
        self.assertEqual(self.a.notification, "Cancelado")
        self.assertEqual(self.revisions(), [])
        self.assertFalse(list(self.home.rglob(".*.part")))
        self.assertEqual((self.home / self.original).read_text(), "antes\nfin\n")
        self.popen.assert_not_called()

    def test_inventory_handles_quota_failure_and_cancellation(self):
        entries, _ = catalog.scan(self.home, lambda: False)
        with patch("workspace.os.statvfs", side_effect=OSError()):
            pins, folders, available = workspace.inventory(self.home, entries, lambda: False)
        self.assertEqual(pins, [])
        self.assertIn("Curso", folders)
        self.assertIsNone(available)
        with self.assertRaises(InterruptedError):
            workspace.inventory(self.home, entries, lambda: True)
        self.popen.assert_not_called()


if __name__ == "__main__":
    unittest.main()
