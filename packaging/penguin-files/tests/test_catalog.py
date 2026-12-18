# SPDX-License-Identifier: GPL-3.0-or-later
import dataclasses
import hashlib
import os
from pathlib import Path
import tempfile
import time
import unittest
from unittest.mock import patch
import weakref

import catalog as c


def running():
    return False


class CatalogTests(unittest.TestCase):
    def setUp(self):
        work = tempfile.TemporaryDirectory()
        self.addCleanup(work.cleanup)
        self.home = Path(work.name) / "user"
        self.home.mkdir()

    def write(self, name, data=b"x"):
        path = self.home / name
        path.parent.mkdir(parents=True, exist_ok=True)
        path.write_bytes(data)
        return path

    def files(self):
        entries, limited = c.scan(str(self.home), running)
        self.assertFalse(limited)
        return entries

    def test_only_visible_local_regular_files(self):
        self.write("Fotos/café.jpg")
        self.write("nota.txt")
        for path in (".bashrc", "private/.git/config", ".private/key", "a\tb", "a\nb",
                     "bidi\u202ezip.pdf", "línea\u2028", "dir:archivo", "prueba\\doc",
                     "prueba ", " texto", "\ufffd"):
            self.write(path)
        private = self.write("../fuera")
        (self.home / "link").symlink_to(private)
        (self.home / "sub").symlink_to(self.home.parent)
        (self.home / "bucle").symlink_to(self.home)
        os.mkfifo(self.home / "canal")
        entries = self.files()
        self.assertCountEqual([e.path for e in entries], ["nota.txt", "Fotos/café.jpg"])
        self.assertEqual(c.resolve(self.home, "Fotos/café.jpg"), next(e for e in entries if "/" in e.path))

    def test_scan_order_path_matching(self):
        self.write("Revisión final/AÑO 2025.txt")
        self.write("Revisión 2/Año 2026.txt")
        self.write("Nueva.txt")
        for number, name in enumerate(("Revisión final/AÑO 2025.txt", "Nueva.txt", "Revisión 2/Año 2026.txt")):
            os.utime(self.home / name, (number + 1, number + 1))
        entries = self.files()
        self.assertEqual("Revisión 2/Año 2026.txt", entries[0].path)
        self.assertEqual(c.search(entries, "ANO  REVisioN"), [entries[0], entries[2]])
        self.assertEqual(c.search(entries, "2025 revisio\u0301n"), [entries[2]])
        self.assertEqual(c.search(entries, ""), entries)
        self.assertEqual(c.search(entries, ".*"), [])

    def test_path_index_belongs_to_entries_and_is_rebuilt_for_replacements(self):
        self.write("Informes/Marzo/Straße año.txt")
        self.write("año.bak")
        entries = self.files()
        item = next(e for e in entries if "/" in e.path)
        with patch.object(c, "_fold", wraps=c._fold) as fold:
            for query in ("ANO informes", "informes informes año", "strasse", "MARZO año"):
                self.assertEqual(c.search(iter(entries), query), [item])
            self.assertEqual(fold.call_count, 4)  # Only the query changes.
        renamed = dataclasses.replace(item, path="Resumen.txt")
        self.assertEqual(c.search([renamed], "informes"), [])
        self.assertEqual(c.search([renamed], "resumen"), [renamed])
        self.assertIsNot(renamed, item)
        ref = weakref.ref(item)
        del item, entries
        self.assertIsNone(ref())

    def test_bad_lookup_or_forged_entry(self):
        private = self.write("../private")
        visible = self.write("ok")
        (self.home / "link").symlink_to(visible)
        (self.home / "dir").symlink_to(self.home.parent)
        os.mkfifo(self.home / "pipe")
        item = self.files()[0]
        for name in ("", ".", "..", "../private", "dir/private", "/ok", os.fspath(private),
                     "link", "ok\0foo", "a//b", "pipe", "a/./ok", "a/../ok", "ok/"):
            with self.subTest(path=name):
                with self.assertRaises(OSError):
                    c.resolve(self.home, name)
                with self.assertRaises(OSError):
                    with c.open_entry(self.home, dataclasses.replace(item, path=name)):
                        self.fail("Unexpected file open")

    def test_disallow_linked_or_invalid_home(self):
        link = self.home.parent / "other"
        link.symlink_to(self.home)
        for home in (link, "/", ".", "home", "/home/../anything"):
            with self.assertRaises(OSError):
                c.scan(home, running)

    def test_reject_replaced_file_even_with_same_size_and_time(self):
        path = self.write("data", b"old")
        item = self.files()[0]
        path.rename(self.home / "old")
        self.write("data", b"new")
        os.utime(path, ns=(item.mtime_ns, item.mtime_ns))
        with self.assertRaises(OSError):
            c.digest(self.home, item, running)
        self.assertEqual(c.find_text(self.home, [item], "new", running), ([], True))

    def test_reject_rewritten_inode_with_restored_mtime(self):
        path = self.write("data", b"old")
        old = self.files()[0]
        time.sleep(0.01)  # Cross a clock tick before changing the same inode.
        path.write_bytes(b"new")
        os.utime(path, ns=(old.mtime_ns, old.mtime_ns))
        new = c.resolve(self.home, "data")
        self.assertEqual(dataclasses.replace(new, ctime_ns=old.ctime_ns), old)
        self.assertNotEqual(new, old)
        with self.assertRaises(OSError):
            c.digest(self.home, old, running)
        self.assertEqual(c.find_text(self.home, [old], "new", running), ([], True))
        self.assertEqual(c.find_text(self.home, [new], "new", running), ([(new, 1, "new")], False))

    def test_recheck_file_and_ancestor_at_end(self):
        path = self.write("dir/visible")
        item = self.files()[0]
        with self.assertRaises(OSError):
            with c.open_entry(self.home, item) as f:
                self.assertEqual(b"x", f.read())
                path.write_bytes(b"edited")
        self.assertTrue(f.closed)
        item = self.files()[0]
        with self.assertRaises(OSError):
            with c.open_entry(self.home, item) as f:
                path.parent.rename(self.home / "other")
                path.parent.symlink_to(self.home / "other")
        self.assertTrue(f.closed)

    def test_scan_limits(self):
        self.write("a")
        self.write("b")
        self.write("c/d/e/f")
        for limit in ("MAX_DEPTH", "MAX_FILES", "MAX_VISITS", "MAX_PATH_BYTES"):
            with patch.object(c, limit, 1):
                entries, limited = c.scan(self.home, running)
                self.assertTrue(limited)
                if limit == "MAX_DEPTH":
                    self.assertNotIn("c/d/e/f", [e.path for e in entries])
                else:
                    self.assertLessEqual(len(entries), 1)
        with patch.object(c, "MAX_DEPTH", 3):
            self.assertEqual(3, len(self.files()))

    def test_sha256_and_stream_cancellation(self):
        data = bytes(range(256)) * 4100
        self.write("data", data)
        item = self.files()[0]
        self.assertEqual(c.digest(self.home, item, running), hashlib.sha256(data).hexdigest())
        ticks = iter([False, False, True])
        with self.assertRaises(InterruptedError):
            c.digest(self.home, item, lambda: next(ticks))

    def test_unicode_literal_and_control_safe_extract(self):
        line = "x" * 250 + "Straße\x1b[A]\u202e" + "y" * 130
        self.write("text", ("\ufeffa\r\n" + line + "\nCafe\u0301\t[a]\rfin").encode())
        self.write("binary", b"text\0[a]")
        self.write("unknown", b"[a]\xff")
        matches, limited = c.find_text(self.home, self.files(), "[a]", running)
        self.assertFalse(limited)
        self.assertEqual([2, 3], [match[1] for match in matches])
        for _, _, text in matches:
            self.assertLessEqual(len(text), c.SNIPPET)
            self.assertTrue(all(ch not in text for ch in "\x1b\u202e\t\r\n"))
        self.assertIn("[A]", matches[0][2])
        for text, number in (("STRASSE", 2), ("café", 3), ("fin", 4)):
            found, _ = c.find_text(self.home, self.files(), text, running)
            self.assertEqual([number], [e[1] for e in found])
        self.assertEqual(c.find_text(self.home, self.files(), " ", running), ([], False))

    def test_literal_search_block_boundaries_and_line_limit(self):
        exact = "ok" + "x" * (65_536 - 2)
        # A CRLF counts as one character. The last line has no terminator.
        text = ("\ufeff" + exact[:-1] + "\r\n" + exact + "\r" + "ok\r\n" +
                exact * 3 + "\n\n" + exact)
        self.write("log", text.encode())
        rows, partial = c.find_text(self.home, self.files(), "OK", running)
        self.assertTrue(partial)
        self.assertEqual([number for _, number, _ in rows], [1, 3, 6])
        self.assertTrue(all(extract.startswith("ok") for _, _, extract in rows))

    def test_expanding_unicode_offsets_line_numbers_and_literal_boundaries(self):
        long_line = "ß" * 200 + "Cafe\u0301.*" + "y" * 300
        self.write("log", ("ß\n\nÅ\r\n" + long_line + "\rcafé.* café.*\nß\nCafé.*").encode())
        rows, partial = c.find_text(self.home, self.files(), "CAFÉ.*", running)
        self.assertFalse(partial)
        self.assertEqual([n for _, n, _ in rows], [4, 5, 7])
        self.assertIn("Café.*", rows[0][2])
        self.assertEqual(rows[1][2], "café.* café.*")
        self.assertEqual(c.find_text(self.home, self.files(), "ß\ncafé", running), ([], False))

    def test_long_log_cancel_after_read_and_discard_invalid_tails(self):
        self.write("log", b"x\n" * 350_000 + b"target")
        self.write("invalid", b"target\n" + b"x\n" * 50_000 + b"\xff")
        self.write("binary", b"target\n" + b"x\n" * 50_000 + b"\0")
        entries = self.files()
        rows, partial = c.find_text(self.home, entries, "target", running)
        self.assertFalse(partial)
        self.assertEqual([(e.path, n) for e, n, _ in rows], [("log", 350_001)])
        with patch.object(c, "_hits", wraps=c._hits) as hits:
            with self.assertRaises(InterruptedError):
                c.find_text(self.home, entries, "missing", lambda: hits.call_count > 0)
            self.assertEqual(hits.call_count, 1)

    def test_text_work_budgets_and_clipping(self):
        self.write("big", b"x\n" * 1000)
        self.write("small", b"x")
        for limit in ("TEXT_TOTAL", "TEXT_FILE", "TEXT_RESULTS"):
            with patch.object(c, limit, 1):
                rows, limited = c.find_text(self.home, self.files(), "x", running)
                self.assertTrue(limited)
                self.assertEqual(1, len(rows))

    def test_duplicates_by_digest_not_name_size_or_inode(self):
        a = self.write("one", b"same")
        self.write("two", b"same")
        self.write("three", b"diff")
        self.write("four", b"same!")
        os.link(a, self.home / "alias")
        entries = self.files()
        with patch.object(c, "digest", wraps=c.digest) as digest:
            groups, limited = c.duplicates(self.home, entries, running)
            self.assertEqual(3, digest.call_count)
        self.assertFalse(limited)
        self.assertEqual(1, len(groups))
        self.assertEqual(2, len({item.ino for item in groups[0]}))
        self.assertIn("two", [item.path for item in groups[0]])
        with patch.object(c, "DUPLICATE_TOTAL", 7):
            self.assertEqual(([], True), c.duplicates(self.home, entries, running))
        self.assertEqual(self.files(), entries)

    def test_stale_candidate_is_not_reported(self):
        self.write("one")
        other = self.write("two")
        entries = self.files()
        other.unlink()
        self.assertEqual(([], True), c.duplicates(self.home, entries, running))

    def test_cancellation_releases_descriptors(self):
        path = self.write("dir/doc", b"hello")
        self.write("other", path.read_bytes())
        entries = self.files()
        for func in (lambda cancel: c.scan(self.home, cancel),
                     lambda cancel: c.find_text(self.home, entries, "hello", cancel),
                     lambda cancel: c.duplicates(self.home, entries, cancel)):
            with self.assertRaises(InterruptedError):
                func(lambda: True)
        before = len(os.listdir("/proc/self/fd"))
        for _ in range(10):
            with self.assertRaises(InterruptedError):
                c.scan(self.home, iter([False, False, True]).__next__)
            self.assertEqual(1, len(c.duplicates(self.home, entries, running)[0]))
        self.assertEqual(len(os.listdir("/proc/self/fd")), before)


if __name__ == "__main__":
    unittest.main()
