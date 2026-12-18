# SPDX-License-Identifier: GPL-3.0-or-later
"""Headless controller tests with a temporary home. No display, D-Bus or external apps."""
import hashlib
import os
from pathlib import Path
import tempfile
import threading
import unittest
from unittest.mock import patch
import zipfile

import bundle
import explorer


class ExplorerTests(unittest.TestCase):
    def setUp(self):
        temp = tempfile.TemporaryDirectory()
        self.addCleanup(temp.cleanup)
        self.home = Path(temp.name) / "user"
        self.home.mkdir()
        self.enterContext(patch.dict(os.environ, {"HOME": str(self.home)}))
        self.popen = self.enterContext(patch("explorer.subprocess.Popen"))
        self.popen.return_value.poll.return_value = None
        self.a = self.put("Trabajo/Versión 1.txt", b"alpha\nbeta\n", 4)
        self.b = self.put("Trabajo/Versión 2.txt", b"alpha\ngamma\n", 3)
        self.c = self.put("Texto largo.log", b"1\n2\n3\n4\n5\n6\n7\nALERTA en el servidor\n9\n", 2)
        self.d = self.put("Datos.bin", b"\0\x01", 1)
        self.ui = explorer.Explorer(str(self.home))
        self.addCleanup(self.close)
        self.finish()

    def put(self, name, data, tick):
        f = self.home / name
        f.parent.mkdir(exist_ok=True, parents=True)
        f.write_bytes(data)
        os.utime(f, (tick, tick))
        return name

    def close(self):
        self.ui.close()
        if self.ui.thread:
            self.ui.thread.join(timeout=3)
            self.assertFalse(self.ui.thread.is_alive())

    def finish(self):
        """Wait for a worker and dispatch the result as the UI event loop would."""
        for _ in range(4):
            if not self.ui.busy:
                return
            worker = self.ui.thread
            self.assertIsNotNone(worker)
            worker.join(timeout=3)
            self.assertFalse(worker.is_alive(), "Worker did not terminate")
            self.ui.tick()
        self.assertFalse(self.ui.busy)

    def press(self, key, ctrl=False, text=""):
        self.ui.key(key, text, ctrl, False)

    def paths(self):
        return [r.entry.path for r in self.ui.rows]

    def mark_pair(self):
        self.press("space")
        self.press("Down")
        self.press("space")
        self.assertEqual(list(self.ui.marked), [self.a, self.b])

    def no_archive(self):
        self.assertFalse(list(self.home.glob("*.zip")))
        self.assertFalse(list(self.home.glob(".*.part")))

    def test_pending_filter_guide(self):
        self.ui.paste("VERSION trab")
        self.press("F1")
        self.press("Escape")
        self.assertEqual(self.paths(), [self.a,self.b])

    def test_only_confirmed_zip_members(self):
        self.ui.action_for("select:0")
        self.ui.action_for("pack")
        self.ui.action_for("select:1")
        self.ui.action_for("clear")
        self.assertEqual(self.ui.body, [self.a])
        self.assertEqual(list(self.ui.marked), [self.a])
        self.ui.action_for("confirm")
        self.finish()
        with zipfile.ZipFile(next(self.home.glob("*.zip"))) as archive:
            self.assertEqual(archive.namelist(), [self.a])

    def test_move_filter_and_keyboard_modes(self):
        ui = self.ui
        self.assertEqual(self.paths(), [self.a, self.b, self.c, self.d])
        ui.showing = 2
        self.press("End")
        self.assertEqual((ui.index, ui.top), (3, 2))
        self.press("Page_Up")
        self.assertEqual(ui.index, 1)
        self.press("Home")
        self.assertEqual((ui.index, ui.top), (0, 0))
        self.press("f", True)
        ui.paste("VERSION trab")
        self.press("Return")
        self.assertEqual(self.paths(), [self.a, self.b])
        self.assertFalse(ui.query_focus)
        self.press("2", True)
        self.assertEqual(self.paths()[0], self.c)
        self.assertEqual(ui.query, "")
        self.press("1", True)
        self.assertEqual(ui.query, "VERSION trab")
        self.assertEqual(self.paths(), [self.a, self.b])
        self.press("Escape")
        self.assertEqual(ui.query, "")
        self.assertEqual(len(ui.rows), 4)

    def test_search_input_and_debounce(self):
        ui = self.ui
        self.press("v", text="v")
        ui.paste("er\ns\u202eion")
        self.assertEqual(ui.query, "version")
        self.press("Home")
        self.press("Delete")
        self.assertEqual(ui.query, "ersion")
        self.press("a", True)
        ui.paste("Datos")
        ui.pending = 0
        self.assertTrue(ui.tick())
        self.assertEqual(self.paths(), [self.d])
        self.press("Escape")
        self.assertFalse(ui.query_focus)
        self.press("f", True)
        ui.paste("a" * 1000)
        self.assertEqual((len(ui.query), ui.cursor), (200, 200))

    def test_compare_during_pending_filter(self):
        self.mark_pair()
        self.ui.paste("versión 2")
        self.ui.action_for("compare")
        self.finish()
        self.assertEqual(self.ui.page, "diff")
        self.press("Escape")
        self.assertEqual(self.paths(), [self.b])

    def test_idle_without_timer_and_active_deadline(self):
        self.assertIsNone(self.ui.wait_ms())
        self.ui.paste("test")
        self.assertLessEqual(self.ui.wait_ms(), 120)
        self.ui.filter()
        self.assertIsNone(self.ui.wait_ms())
        self.ui.note("Temporal")
        self.assertLessEqual(self.ui.wait_ms(),4500)

    def test_pasted_reference_requires_unchanged_file_and_exact_digest(self):
        self.press("Return")
        self.finish()
        self.press("h")
        self.finish()
        actual = self.ui.body[0]
        self.ui.paste(actual.upper())
        self.finish()
        self.assertIs(self.ui.verified, True)
        self.ui.paste("0"*64)
        self.finish()
        self.assertIs(self.ui.verified, False)
        self.ui.paste("this text is private")
        self.assertIsNone(self.ui.verified)
        self.assertNotIn("private", self.ui.notification)
        (self.home / self.a).write_bytes(b"edited")
        self.ui.paste(actual)
        self.finish()
        self.assertIsNone(self.ui.verified)
        self.assertTrue(self.ui.notification)

    def test_move_between_hits_deep_in_log(self):
        self.put("Informe.log", b"linea\r\n"*10000 + b"ALERTA final\n", 11)
        self.press("F5")
        self.finish()
        self.press("3", True)
        self.ui.paste("alerta")
        self.press("Return")
        self.finish()
        self.assertEqual(len(self.ui.rows), 2)
        self.press("Return")
        self.finish()
        self.assertEqual(self.ui.line, 10001)
        self.assertIn("10001  ALERTA final", self.ui.body[self.ui.match_position-1])
        self.assertLess(len(self.ui.body), 100)
        self.press("F3")
        self.finish()
        self.assertEqual(self.ui.line, 8)
        self.ui.key("F3", "", False, True)
        self.finish()
        self.assertEqual(self.ui.line, 10001)
        self.press("Escape")
        self.assertEqual(self.ui.index, 0)

    def test_compare_keeps_selection_across_views(self):
        ui = self.ui
        self.mark_pair()
        self.press("d", True)
        self.finish()
        self.assertEqual(ui.page, "diff")
        self.assertIn("-beta", ui.body)
        self.assertIn("+gamma", ui.body)
        self.press("Escape")
        self.assertEqual(ui.page, "list")
        self.assertEqual(list(ui.marked), [self.a, self.b])
        self.press("2", True)
        self.press("f", True)
        ui.paste("datos")
        self.press("Return")
        self.assertEqual(self.paths(), [self.d])
        self.assertEqual(list(ui.marked), [self.a, self.b])
        self.press("Escape")
        self.press("Escape")
        self.assertFalse(ui.marked)
        self.assertFalse(ui.closed)
        self.no_archive()

    def test_refresh_drops_only_changed_or_removed_marks(self):
        self.mark_pair()
        self.put(self.b, b"replacement", 10)
        self.press("F5")
        self.finish()
        self.assertEqual(list(self.ui.marked), [self.a])
        self.assertEqual(self.paths()[0], self.b)
        self.assertTrue(self.ui.notification)
        (self.home / self.a).unlink()
        self.press("F5")
        self.finish()
        self.assertFalse(self.ui.marked)
        self.assertNotIn(self.a, self.paths())

    def test_preview_hash_and_binary_fallback(self):
        ui = self.ui
        self.press("KP_Enter")
        self.finish()
        self.assertEqual(ui.page, "detail")
        self.assertEqual(ui.subject.path, self.a)
        self.assertIn("beta", ui.body[1])
        self.press("h")
        self.finish()
        self.assertEqual(ui.page, "hash")
        self.assertEqual(ui.body, [hashlib.sha256((self.home / self.a).read_bytes()).hexdigest()])
        self.press("space")
        self.press("BackSpace")
        self.assertIn(self.a, ui.marked)
        self.assertIsNone(ui.subject)
        self.press("End")
        self.press("Return")
        self.finish()
        self.assertEqual(ui.page, "detail")
        self.assertIn("UTF-8", "\n".join(ui.body))
        self.popen.assert_not_called()

    def test_text_search_is_explicit_and_opens_near_match(self):
        ui = self.ui
        ui.showing = 3
        self.press("3", True)
        ui.paste("alerta")
        ui.pending = 0
        ui.tick()
        self.assertFalse(ui.busy)
        self.assertFalse(ui.rows)
        self.press("Return")
        self.finish()
        self.assertEqual(self.paths(), [self.c])
        self.assertEqual(ui.rows[0].number, 8)
        self.assertIn("ALERTA", ui.rows[0].hint)
        self.press("Return")
        self.finish()
        self.assertEqual(ui.page, "detail")
        self.assertLessEqual(ui.detail_top, 7)
        self.assertGreater(ui.detail_top + ui.showing, 7)
        self.assertIn("ALERTA", ui.body[7])
        self.popen.assert_not_called()

    def test_duplicates_require_opt_in_and_keep_sources(self):
        twin = self.put("Copia.txt", (self.home / self.a).read_bytes(), 5)
        self.press("F5")
        self.finish()
        self.press("4", True)
        self.assertFalse(self.ui.rows)
        self.assertFalse(self.ui.busy)
        self.press("Return")
        self.finish()
        self.assertCountEqual(self.paths(), [twin, self.a])
        self.assertEqual(self.ui.rows[0].hint, self.ui.rows[1].hint)
        self.assertEqual((self.home / twin).read_bytes(), (self.home / self.a).read_bytes())

    def test_no_archive_without_explicit_confirmation(self):
        ui = self.ui
        with patch("explorer.bundle.write_zip") as pack:
            ui.action_for("pack")
            self.assertEqual(ui.page, "list")
            self.mark_pair()
            ui.action_for("confirm")
            self.assertEqual(ui.page, "list")
            self.press("b", True)
            self.assertEqual(ui.page, "confirm")
            self.assertEqual(ui.body, [self.a, self.b])
            self.press("Escape")
            self.assertEqual(ui.page, "list")
            self.assertEqual(list(ui.marked), [self.a, self.b])
            ui.action_for("confirm")
            ui.action_for("pack")
            self.press("BackSpace")
            self.assertEqual(ui.page, "list")
            ui.action_for("pack")
            ui.close()
            self.finish()
            pack.assert_not_called()
        self.no_archive()

    def test_confirmed_zip_preserves_paths_bytes_selection_and_refreshes(self):
        ui = self.ui
        self.mark_pair()
        self.press("b", True)
        self.no_archive()
        self.press("Return")
        self.finish()
        self.assertEqual(ui.page, "packed", ui.notification)
        self.assertFalse(ui.marked)
        archive = self.home / ui.body[0]
        self.assertEqual(list(self.home.glob("*.zip")), [archive])
        with zipfile.ZipFile(archive) as z:
            self.assertEqual(z.namelist(), [self.a, self.b])
            for path in (self.a, self.b):
                self.assertEqual(z.read(path), (self.home / path).read_bytes())
            self.assertIsNone(z.testzip())
        self.press("Return")
        self.finish()
        self.assertEqual(ui.page, "list")
        self.assertIn(archive.name, self.paths())

    def test_zip_refuses_changed_input_and_keeps_selection_for_review(self):
        ui = self.ui
        self.mark_pair()
        ui.action_for("pack")
        self.put(self.b, b"file changed", 7)
        ui.action_for("confirm")
        self.finish()
        self.assertTrue(ui.notification)
        self.assertNotEqual(ui.page, "packed")
        self.assertEqual(list(ui.marked), [self.a, self.b])
        self.no_archive()

    def test_escape_cancels_worker_and_cleans_unpublished_zip(self):
        ui = self.ui
        entered = threading.Event()
        resume = threading.Event()
        build = bundle._build

        def paused(*args, **kwargs):
            entered.set()
            if not resume.wait(2):
                raise AssertionError("Cancellation not sent")
            return build(*args, **kwargs)

        with patch("bundle._build", paused):
            self.mark_pair()
            ui.action_for("pack")
            ui.action_for("confirm")
            try:
                self.assertTrue(entered.wait(2))
                self.assertTrue(ui.busy)
                self.press("Escape")
                self.assertTrue(ui.cancel.is_set())
            finally:
                resume.set()
            self.finish()
        self.assertIn("cancel", ui.notification.lower())
        self.assertEqual(list(ui.marked), [self.a, self.b])
        self.no_archive()

    def test_project_passes_literal_paths_only_and_refuses_replaced_file(self):
        ui = self.ui
        name = self.put("Notas varias/ejemplo ' (2).txt", b"test", 8)
        self.press("F5")
        self.finish()
        self.press("Return")
        self.finish()
        subject = self.home / name
        self.press("t", True)
        self.assertEqual(self.popen.call_count, 2)
        viewer, terminal = self.popen.call_args_list
        self.assertEqual(viewer.args[0], ["/usr/bin/thunar", str(subject.parent)])
        self.assertIn("--working-directory=" + str(subject.parent), terminal.args[0])
        self.assertTrue(all(not call.kwargs.get("shell") for call in (viewer, terminal)))
        subject.unlink()
        subject.symlink_to(self.home / self.b)
        self.press("Return")
        self.assertTrue(ui.notification)
        self.assertEqual(self.popen.call_count, 2)

    def test_touch_drag_does_not_open_row_and_secondary_click_marks(self):
        ui = self.ui
        ui.showing = 1
        ui.zoom = 2.0
        ui.hits = [("file:0", 0, 0, 100, 100)]
        ui.pointer("down", 50, 180)
        ui.pointer("move", 50, 10)
        ui.pointer("up", 50, 10)
        self.assertGreater(ui.top, 0)
        self.assertFalse(ui.busy)
        self.assertEqual(ui.page, "list")
        ui.hits = [("file:1", 0, 0, 100, 100)]
        ui.pointer("right", 180, 90)
        self.assertEqual(list(ui.marked), [self.b])
        self.popen.assert_not_called()


if __name__ == "__main__":
    unittest.main()
