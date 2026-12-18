# SPDX-License-Identifier: GPL-3.0-or-later
import errno
from pathlib import Path
import tempfile
import unittest
from dataclasses import replace
from types import SimpleNamespace
from unittest.mock import patch
import zipfile

from bundle import compare, preview, write_zip
from catalog import resolve


def go():
    return False


class BundleTest(unittest.TestCase):
    def setUp(self):
        temp = tempfile.TemporaryDirectory()
        self.addCleanup(temp.cleanup)
        self.top = Path(temp.name)
        self.root = self.top / "home"
        self.root.mkdir()
        self.home = str(self.root)

    def file(self, name, data):
        path = self.root / name
        path.parent.mkdir(parents=True, exist_ok=True)
        path.write_bytes(data)
        return resolve(self.home, name)

    def test_roundtrip_private_and_relative(self):
        data = {"Fuentes/a uno.txt": b"dos", "vacío.txt": b"",
                "datos.bin": bytes(range(256)) * 8200, "🔎.txt": b"x"}
        files = [self.file(name, blob) for name, blob in data.items()]
        self.file("omitido", b"omit")
        name = write_zip(self.home, files, go)
        self.assertRegex(name, r"^Penguin-\d{8}-\d{6}\.zip$")
        path = self.root / name
        self.assertEqual(path.stat().st_mode & 0o777, 0o600)
        self.assertFalse(any(self.root.glob("*.part")))
        with zipfile.ZipFile(path) as archive:
            self.assertIsNone(archive.testzip())
            self.assertEqual(archive.namelist(), list(data))
            for info in archive.infolist():
                self.assertEqual(archive.read(info), data[info.filename])
                self.assertEqual(info.external_attr >> 16 & 0o777, 0o600)
                self.assertFalse(info.comment)
                self.assertFalse(info.extra)

    def test_name_collisions_do_not_overwrite_or_follow(self):
        one = self.file("a", b"0")
        target = self.top / "keep"
        target.write_bytes(b"untouched")
        base = self.root / "Penguin-demo.zip"
        base.symlink_to(target)
        with patch("bundle.time.strftime", return_value="Penguin-demo"):
            a = write_zip(self.home, [one], go)
            b = write_zip(self.home, [one], go)
        self.assertNotEqual(a, b)
        self.assertTrue(base.is_symlink())
        self.assertEqual(target.read_bytes(), b"untouched")
        self.assertEqual(len(list(self.root.glob("*.zip"))), 3)

    def test_no_traversal_or_hidden_names(self):
        one = self.file("a", b"x")
        for path in ["../other", "x/.oculto", "x//file", "./a", "/abs", "C:x", "x\\b", "a\0b",
                     "line\nb", "x\u202eb", "a/."]:
            with self.subTest(path=path), self.assertRaises((ValueError, OSError)):
                write_zip(self.home, [replace(one, path=path)], go)
        self.assertEqual([x.name for x in self.root.iterdir()], ["a"])

    def test_invalid_or_ambiguous_selection(self):
        one = self.file("a", b"x")
        other = self.file("A", b"y")
        for rows in [[], [one] * 4097, [one, one], [one, other]]:
            with self.assertRaises(ValueError):
                write_zip(self.home, rows, go)
        self.assertFalse(any(self.root.glob("*.zip")))

    def test_changed_source_refused(self):
        one = self.file("a", b"x")
        (self.root / "a").write_bytes(b"modified")
        for op in [lambda: preview(self.home, one, go), lambda: compare(self.home, one, one, go),
                   lambda: write_zip(self.home, [one], go)]:
            with self.assertRaises(OSError):
                op()
        self.assertEqual(list(self.root.iterdir()), [self.root / "a"])

    def test_replaced_directory_ignored(self):
        one = self.file("sub/a", b"x")
        (self.root / "sub").rename(self.top / "moved")
        (self.root / "sub").symlink_to(self.top / "moved")
        with self.assertRaises(OSError):
            write_zip(self.home, [one], go)
        self.assertEqual(list(self.root.iterdir()), [self.root / "sub"])

    def test_low_space_aborts_before_writing(self):
        one = self.file("a", b"x")
        low = SimpleNamespace(f_bavail=1, f_frsize=1024)
        with patch("bundle.os.fstatvfs", return_value=low), self.assertRaises(OSError) as exc:
            write_zip(self.home, [one], go)
        self.assertEqual(exc.exception.errno, errno.ENOSPC)
        self.assertEqual(list(self.root.iterdir()), [self.root / "a"])

    def test_no_publish_if_sync_fails(self):
        one = self.file("a", b"x")
        with patch("bundle.os.fsync", side_effect=OSError("I/O")), self.assertRaises(OSError):
            write_zip(self.home, [one], go)
        self.assertEqual(list(self.root.iterdir()), [self.root / "a"])

    def test_cancellation_during_build_and_verification(self):
        one = self.file("a", b"X" * (1 << 20))
        for stop in (5, 16):
            calls = 0

            def cancel():
                nonlocal calls
                calls += 1
                return calls >= stop

            with self.assertRaises(InterruptedError):
                write_zip(self.home, [one], cancel)
            self.assertEqual(list(self.root.iterdir()), [self.root / "a"])

    def test_cancel_does_not_remove_a_substituted_file(self):
        one = self.file("a", b"x")
        saved = self.top / "preserved"
        saved.write_bytes(b"keep")

        def cancel():
            for temp in self.root.glob("*.part"):
                temp.unlink()
                temp.symlink_to(saved)
                return True
            return False

        with self.assertRaises(InterruptedError):
            write_zip(self.home, [one], cancel)
        self.assertTrue(next(self.root.glob("*.part")).is_symlink())
        self.assertEqual(saved.read_bytes(), b"keep")

    def test_failed_zip_verification_discards_temp(self):
        one = self.file("a", b"alpha")
        with patch("bundle.zipfile.ZipExtFile.read", return_value=b"other"), self.assertRaises(ValueError):
            write_zip(self.home, [one], go)
        self.assertEqual(list(self.root.iterdir()), [self.root / "a"])

    def test_safe_preview_limits_lines_and_terminal_controls(self):
        one = self.file("a", "Nombre\r\n\x1b[31m\u202e\u0085\tfin\n".encode() + b"a\n" * 800)
        shown = preview(self.home, one, go)
        self.assertIn("   1  Nombre\n", shown)
        self.assertIn("   2  \\x1b[31m\\u202e\\x85\\tfin", shown)
        for control in "\r\x1b\u202e\u0085\t":
            self.assertNotIn(control, shown)
        self.assertEqual(len(shown.splitlines()), 601)
        self.assertIn("parcial", shown)

    def test_preview_partial_multibyte_and_empty(self):
        split = self.file("a", b"x" * 65535 + "í".encode())
        self.assertIn("parcial", preview(self.home, split, go))
        self.assertIn("vacío", preview(self.home, self.file("empty", b""), go))

    def test_compare_diff_and_final_lf(self):
        a = self.file("first", b"start\nold\nend")
        b = self.file("second", b"start\nnew\nend\n")
        shown = compare(self.home, a, b, go)
        self.assertIn("--- first\n+++ second\n@@", shown)
        self.assertIn("-old", shown)
        self.assertIn("+new", shown)
        self.assertIn("Sin salto de línea final", shown)
        self.assertIn("idénticos", compare(self.home, a, a, go))

    def test_diff_distinguishes_bom_cr_and_controls(self):
        a = self.file("a", b"start\r\n")
        b = self.file("b", "\ufeffstart\n\x1b[2J\u2066".encode())
        shown = compare(self.home, a, b, go)
        self.assertIn("\\r", shown)
        self.assertIn("\\ufeffstart", shown)
        self.assertIn("\\x1b[2J\\u2066", shown)
        self.assertNotIn("\x1b", shown)

    def test_binary_or_invalid_utf8_refused(self):
        for chunk in (b"\x00", b"\xff", b"\xc3"):
            one = self.file("a", chunk)
            with self.assertRaises(ValueError):
                preview(self.home, one, go)
            with self.assertRaises(ValueError):
                compare(self.home, one, one, go)

    def test_compare_bounded_and_cancellable(self):
        a = self.file("a", b"a\n" * 2001)
        b = self.file("b", b"b" * (257 << 10))
        for item in (a, b):
            with self.assertRaises(ValueError):
                compare(self.home, item, item, go)
        with self.assertRaises(InterruptedError):
            compare(self.home, a, b, lambda: True)
        with self.assertRaises(InterruptedError):
            preview(self.home, b, lambda: True)
        c = self.file("c", b"foo\n" * 1900)
        d = self.file("d", b"bar\n" * 1900)
        text = compare(self.home, c, d, go)
        self.assertIn("parcial", text)
        self.assertLessEqual(len(text.splitlines()), 1201)


if __name__ == "__main__":
    unittest.main()
