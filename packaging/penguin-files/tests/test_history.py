# SPDX-License-Identifier: GPL-3.0-or-later
import errno
import hashlib
import os
import tempfile
import unittest
from dataclasses import replace
from pathlib import Path
from types import SimpleNamespace
from unittest.mock import patch

import catalog
import history


def go():
    return False


class HistoryTests(unittest.TestCase):
    def setUp(self):
        temp = tempfile.TemporaryDirectory()
        self.addCleanup(temp.cleanup)
        self.top = Path(temp.name)
        self.root = self.top / "home"
        self.root.mkdir()
        self.home = str(self.root)
        self.store = self.root.joinpath(*history._ROOT)

    def write(self, name="nota.txt", data=b"texto"):
        path = self.root / name
        path.parent.mkdir(parents=True, exist_ok=True)
        path.write_bytes(data)
        return catalog.resolve(self.home, name)

    def keep(self, name="nota.txt", data=b"texto"):
        return history.snapshot(self.home, self.write(name, data), go)

    def record(self, revision):
        return self.store / (revision.token + ".rev")

    def assert_clean(self):
        self.assertEqual(list(self.root.rglob("*.part")), [])

    def assert_refused(self, token):
        for op in (history.check, history.compare, history.restore):
            with self.subTest(op=op), self.assertRaises(ValueError):
                op(self.home, token, go)
        self.assert_clean()
        self.assertFalse(any(self.root.glob("Recuperado-*")))

    def test_listing_does_not_initialize_storage(self):
        self.assertEqual(history.revisions(self.home, go), [])
        self.assertEqual(history.revisions(self.home, go, "proyecto/borrado.txt"), [])
        self.assertEqual(list(self.root.iterdir()), [])
        self.assert_refused("0" * 16)
        self.assertEqual(list(self.root.iterdir()), [])

    def test_private_roundtrip_and_detached_restore(self):
        data = bytes(range(256)) * 17000
        path = "Árbol con espacios/📘.bin"
        r = self.keep(path, data)
        self.assertEqual(r.path, path)
        self.assertEqual(r.size, len(data))
        self.assertEqual(r.sha256, hashlib.sha256(data).hexdigest())
        self.assertRegex(r.token, "^[a-f0-9]{16}$")
        self.assertEqual(history.check(self.home, r.token, go), r.sha256)
        self.assertEqual(history.revisions(self.home, go, path), [r])
        self.assertEqual(self.record(r).stat().st_mode & 0o777, 0o600)
        for directory in [self.store, *list(self.store.parents)[:3]]:
            self.assertEqual(directory.stat().st_mode & 0o777, 0o700)
        self.assertEqual([x.path for x in catalog.scan(self.home, go)[0]], [path])
        (self.root / path).unlink()
        (self.root / path).parent.rmdir()
        self.assertEqual(history.revisions(self.home, go, path), [r])
        with self.assertRaisesRegex(ValueError, "actual"):
            history.compare(self.home, r.token, go)
        copy = history.restore(self.home, r.token, go)
        self.assertEqual(copy, "Recuperado-📘.bin")
        self.assertEqual((self.root / copy).read_bytes(), data)
        self.assertEqual((self.root / copy).stat().st_mode & 0o777, 0o600)
        self.assertFalse((self.root / path).exists())
        self.assert_clean()

    def test_recent_first_including_same_second_and_filter(self):
        base = 1_755_555_555_000_000_000
        with patch("history.time.time_ns", side_effect=[base, base + 1, base + 2]):
            a = self.keep()
            b = self.keep("otro", b"")
            c = self.keep(data=b"otro")
        self.assertEqual(a.created, base // 1_000_000_000)
        self.assertEqual(history.revisions(self.home, go), [c, b, a])
        self.assertEqual(history.revisions(self.home, go, "nota.txt"), [c, a])
        self.assertEqual(history.revisions(self.home, go, "nota"), [])
        self.assertEqual((self.root / history.restore(self.home, b.token, go)).read_bytes(), b"")
        self.assertNotEqual(c.sha256, a.sha256)

    def test_recovery_never_replaces_any_prior_name(self):
        r = self.keep()
        self.write(data=b"current")
        existing = self.root / "Recuperado-nota.txt"
        existing.write_bytes(b"keep")
        link = self.root / "Recuperado-2-nota.txt"
        link.symlink_to(self.root / "nota.txt")
        copies = [history.restore(self.home, r.token, go) for _ in range(2)]
        self.assertEqual(copies, ["Recuperado-3-nota.txt", "Recuperado-4-nota.txt"])
        self.assertTrue(link.is_symlink())
        self.assertEqual(existing.read_bytes(), b"keep")
        self.assertEqual((self.root / "nota.txt").read_bytes(), b"current")
        for path in copies:
            self.assertEqual((self.root / path).read_bytes(), b"texto")
        self.assertEqual(history.revisions(self.home, go), [r])

    def test_long_basename_still_restores_as_new_file_with_extension(self):
        r = self.keep("📘" * 62 + ".txt")
        name = history.restore(self.home, r.token, go)
        self.assertTrue(name.endswith(".txt"))
        self.assertLessEqual(len(name.encode()), 255)
        self.assertEqual(catalog.digest(self.home, catalog.resolve(self.home, name), go), r.sha256)

    def test_compare_verified_utf8_diff_is_bounded_and_escaped(self):
        r = self.keep(data="hola\r\nantes\x1b[2J\u202e".encode())
        self.assertIn("idénticos", history.compare(self.home, r.token, go))
        self.write(data="hola\nahora\n".encode())
        shown = history.compare(self.home, r.token, go)
        self.assertIn("-antes\\x1b[2J\\u202e", shown)
        self.assertIn("+ahora", shown)
        self.assertIn("Sin salto de línea", shown)
        self.assertNotIn("\x1b", shown)
        self.assertEqual(set(x.name for x in self.root.iterdir()), {"nota.txt", ".local"})
        self.write(data=b"b\n" * 2001)
        with self.assertRaisesRegex(ValueError, "2000"):
            history.compare(self.home, r.token, go)
        self.write(data=b"b" * (257 << 10))
        with self.assertRaisesRegex(ValueError, "256"):
            history.compare(self.home, r.token, go)

    def test_compare_binary_or_invalid_utf8_refused_but_recoverable(self):
        for raw in [b"\x00data", b"\xff", b"b" * (257 << 10)]:
            r = self.keep(data=raw)
            self.write()
            with self.assertRaises(ValueError):
                history.compare(self.home, r.token, go)
            self.assertEqual((self.root / history.restore(self.home, r.token, go)).read_bytes(), raw)

    def test_invalid_tokens_never_become_paths(self):
        self.keep()
        for token in ("", "f" * 15, "z" * 16, "0" * 17, "../" + "0" * 16, "0" * 16 + "\n",
                      "/tmp/archivo", "0" * 16 + ".rev", None):
            with self.subTest(token=token):
                self.assert_refused(token)

    def test_reject_unsafe_paths_even_when_metadata_checksum_matches(self):
        r = self.keep()
        file = self.record(r)
        entry = catalog.resolve(self.home, r.path)
        for p in ("/tmp/x", "a/.oculto", "../otro", "a//b", "C:x", "a\\b", "a\0b",
                  "\u202enota", "abc\n", "x" * 256, "a/" * 33 + "x"):
            with self.subTest(path=p):
                with self.assertRaises(ValueError):
                    history.snapshot(self.home, replace(entry, path=p), go)
                with self.assertRaises(ValueError):
                    history.revisions(self.home, go, p)
                header = history._HEADER.pack(b"PSH1", bytes.fromhex(r.token), 12, 5,
                                              bytes.fromhex(r.sha256), len(p.encode())) + p.encode()
                file.write_bytes(header + hashlib.sha256(header).digest() + b"texto")
                self.assertEqual(history.revisions(self.home, go), [])
                self.assert_refused(r.token)

    def test_header_and_payload_corruption_never_restored(self):
        healthy = self.keep("otra")
        r = self.keep()
        file = self.record(r)
        original = file.read_bytes()
        for invalid in [b"", original[:-1], original + b"x", b"X" + original[1:],
                        original[:25] + bytes([original[25] ^ 1]) + original[26:]]:
            file.write_bytes(invalid)
            self.assertEqual(history.revisions(self.home, go), [healthy])
            self.assert_refused(r.token)
        file.write_bytes(original[:-1] + b"0")
        self.assert_refused(r.token)
        self.assertEqual(history.check(self.home, healthy.token, go), healthy.sha256)
        self.assertEqual((self.root / r.path).read_bytes(), b"texto")

    def test_tokens_are_bound_to_the_record(self):
        a = self.keep()
        b = self.keep(data=b"otra")
        self.record(a).write_bytes(self.record(b).read_bytes())
        self.assertEqual(history.revisions(self.home, go), [b])
        self.assert_refused(a.token)

    def test_symlink_directory_cannot_redirect_history(self):
        e = self.write()
        elsewhere = self.top / "outside"
        elsewhere.mkdir()
        (self.root / ".local").symlink_to(elsewhere)
        with self.assertRaises(ValueError):
            history.snapshot(self.home, e, go)
        with self.assertRaises(ValueError):
            history.revisions(self.home, go)
        self.assertEqual(list(elsewhere.iterdir()), [])

    def test_links_fifo_and_shared_permissions_not_accepted(self):
        r = self.keep()
        file = self.record(r)
        outside = self.top / "outside"
        file.rename(outside)
        file.symlink_to(outside)
        self.assert_refused(r.token)
        self.assertEqual(history.revisions(self.home, go), [])
        file.unlink()
        os.mkfifo(file, 0o600)
        self.assert_refused(r.token)
        file.unlink()
        outside.rename(file)
        file.chmod(0o644)
        self.assert_refused(r.token)
        file.chmod(0o600)
        self.store.chmod(0o755)
        self.assert_refused(r.token)
        with self.assertRaisesRegex(ValueError, "privados"):
            history.revisions(self.home, go)

    def test_changed_original_and_symlinks_refused(self):
        stale = self.write()
        self.write(data=b"cambio")
        with self.assertRaises(ValueError):
            history.snapshot(self.home, stale, go)
        e = self.write()
        r = history.snapshot(self.home, e, go)
        original = self.root / e.path
        outside = self.top / "outside"
        original.rename(outside)
        original.symlink_to(outside)
        with self.assertRaises(ValueError):
            history.snapshot(self.home, e, go)
        with self.assertRaises(ValueError):
            history.compare(self.home, r.token, go)
        self.assertEqual((self.root / history.restore(self.home, r.token, go)).read_bytes(), b"texto")
        self.assertTrue(original.is_symlink())
        self.assertEqual(outside.read_bytes(), b"texto")
        self.assert_clean()

    def test_count_byte_and_disk_limits_do_not_prune(self):
        r = self.keep()
        e = self.write()
        with self.assertRaisesRegex(ValueError, "256 MiB"):
            history.snapshot(self.home, replace(e, size=(256 << 20) + 1), go)
        with patch("history._MAX_COUNT", 1), self.assertRaisesRegex(ValueError, "512"):
            history.snapshot(self.home, e, go)
        with patch("history._MAX_TOTAL", 6), self.assertRaisesRegex(ValueError, "1 GiB"):
            history.snapshot(self.home, e, go)
        low = SimpleNamespace(f_bavail=1, f_frsize=4096)
        with patch("history.os.fstatvfs", return_value=low):
            with self.assertRaisesRegex(ValueError, "64 MiB"):
                history.snapshot(self.home, e, go)
            with self.assertRaisesRegex(ValueError, "64 MiB"):
                history.restore(self.home, r.token, go)
        self.assertEqual(history.revisions(self.home, go), [r])
        self.assertFalse(any(self.root.glob("Recuperado-*")))
        self.assert_clean()

    def test_concurrent_save_or_token_collision_preserves_existing_version(self):
        r = self.keep()
        e = self.write(data=b"new")
        with history._store(self.home, create=True), self.assertRaisesRegex(ValueError, "otra versión"):
            history.snapshot(self.home, e, go)
        with patch("history.secrets.token_hex", return_value=r.token), self.assertRaisesRegex(ValueError, "existe"):
            history.snapshot(self.home, e, go)
        self.assertEqual(history.check(self.home, r.token, go), r.sha256)
        self.assertEqual(history.revisions(self.home, go), [r])
        self.assert_clean()

    def test_cancellation_initial_during_copy_and_reverification(self):
        r = self.keep(data=b"x" * (1 << 20))
        e = catalog.resolve(self.home, r.path)
        for operation, args in [(history.revisions, ()), (history.restore, (r.token,)),
                                (history.snapshot, (e,)), (history.compare, (r.token,)),
                                (history.check, (r.token,))]:
            with self.assertRaises(InterruptedError):
                operation(self.home, *args, lambda: True)
        for op, item in [(history.snapshot, e), (history.restore, r.token)]:
            for stop in (5, 16):
                calls = 0

                def cancel():
                    nonlocal calls
                    calls += 1
                    return calls >= stop

                with self.assertRaises(InterruptedError):
                    op(self.home, item, cancel)
                self.assertEqual(history.revisions(self.home, go), [r])
                self.assert_clean()
                self.assertFalse(any(self.root.glob("Recuperado-*")))

    def test_io_failure_preserves_history_and_does_not_echo_user_data(self):
        r = self.keep()
        e = self.write(data=b"other")
        for attr in ("history.os.fsync", "history.publish"):
            with patch(attr, side_effect=OSError(errno.EIO, "secret-file")):
                for op, item in [(history.snapshot, e), (history.restore, r.token)]:
                    with self.assertRaises(ValueError) as error:
                        op(self.home, item, go)
                    self.assertNotIn("secret-file", str(error.exception))
                    self.assertEqual(history.revisions(self.home, go), [r])
                    self.assert_clean()
                    self.assertFalse(any(self.root.glob("Recuperado-*")))

    def test_readback_catches_corrupt_write_before_publish(self):
        r = self.keep()
        e = self.write(data=b"change")
        real_sync = history._sync

        def faulty_write(stream):
            stream.seek(-1, os.SEEK_END)
            stream.write(b"!")
            return real_sync(stream)

        with patch("history._sync", side_effect=faulty_write):
            for op, item in [(history.snapshot, e), (history.restore, r.token)]:
                with self.assertRaisesRegex(ValueError, "SHA-256"):
                    op(self.home, item, go)
                self.assertEqual(history.revisions(self.home, go), [r])
                self.assert_clean()
                self.assertFalse(any(self.root.glob("Recuperado-*")))

    def test_parent_replaced_during_save_cannot_redirect_output(self):
        e = self.write()
        moved = self.top / "moved"

        def change():
            if not moved.exists() and any(self.store.glob("*.part")):
                self.store.rename(moved)
                self.store.mkdir(mode=0o700)
            return False

        with self.assertRaises(ValueError):
            history.snapshot(self.home, e, change)
        self.assertEqual(list(moved.iterdir()), [])
        self.assertEqual(list(self.store.iterdir()), [])
        self.assertEqual((self.root / e.path).read_bytes(), b"texto")

    def test_changed_record_during_read_rejected(self):
        r = self.keep(data=b"x" * (1 << 20))
        path = self.record(r)
        moved = self.top / "moved"

        def change():
            if not moved.exists() and any(self.root.glob("*.part")) and calls[0] == 3:
                path.rename(moved)
                path.write_bytes(b"replacement")
            calls[0] += 1
            return False

        calls = [0]
        with self.assertRaises(ValueError):
            history.restore(self.home, r.token, change)
        self.assertEqual(path.read_bytes(), b"replacement")
        self.assert_clean()
        self.assertFalse(any(self.root.glob("Recuperado-*")))

    def test_replaced_temporary_never_deleted_or_published(self):
        r = self.keep()
        outside = self.top / "outside"
        outside.write_bytes(b"keep")

        def change():
            for temp in self.root.glob("*.part"):
                if not temp.is_symlink():
                    temp.unlink()
                    temp.symlink_to(outside)
            return False

        with self.assertRaises(ValueError):
            history.restore(self.home, r.token, change)
        self.assertTrue(next(self.root.glob("*.part")).is_symlink())
        self.assertEqual(outside.read_bytes(), b"keep")
        self.assertFalse(any(self.root.glob("Recuperado-*")))


if __name__ == "__main__":
    unittest.main()
