# SPDX-License-Identifier: GPL-3.0-or-later
"""Local command upgrades must leave the previous command and other files intact."""
import hashlib
import os
from pathlib import Path
import sys
import tempfile
import unittest
from unittest.mock import patch

import integrate
import terminal


class InstallUpgrade(unittest.TestCase):
    @classmethod
    def setUpClass(cls):
        cls.current = integrate.command()
        # The suite ships without the old executable. Pin an isolated fixture
        # for the digest comparison, never a filename or a shared prefix.
        cls.previous = b"#!/usr/bin/python3 -I\nPK-previous"

    def setUp(self):
        temp = tempfile.TemporaryDirectory()
        self.addCleanup(temp.cleanup)
        self.home = Path(temp.name) / "home"
        self.folder = self.home / ".local/bin"
        self.folder.mkdir(parents=True)
        self.command = self.folder / "ps-archivos"
        self.alternate = self.folder / "ps-archivos-36"
        self.source = Path(temp.name) / "session.pyz"
        self.write(self.source, self.current)
        self.enterContext(patch.object(sys, "argv", [str(self.source)]))
        self.enterContext(patch.object(terminal, "_PREVIOUS_SHA256", hashlib.sha256(self.previous).hexdigest()))

    @staticmethod
    def write(path, data):
        path.write_bytes(data)
        path.chmod(0o700)

    def install(self, cancel=lambda: False):
        return terminal.install(str(self.home), cancel)

    def test_existing_current_is_reused_in_place(self):
        self.assertEqual(self.install(), "~/.local/bin/ps-archivos")
        before = self.command.stat()
        with patch.object(terminal, "publish", side_effect=AssertionError):
            self.assertEqual(self.install(), "~/.local/bin/ps-archivos")
        self.assertEqual(self.command.read_bytes(), self.current)
        self.assertEqual(before.st_ino, self.command.stat().st_ino)
        self.assertEqual(before.st_ctime_ns, self.command.stat().st_ctime_ns)
        self.assertEqual(list(self.folder.iterdir()), [self.command])

    def test_verified_upgrade_preserves_both_commands(self):
        self.write(self.command, self.previous)
        before = self.command.stat()
        self.assertEqual(self.install(), "~/.local/bin/ps-archivos-36")
        after = self.alternate.stat()
        with patch.object(terminal, "publish", side_effect=AssertionError):
            self.assertEqual(self.install(), "~/.local/bin/ps-archivos-36")
        self.assertEqual(before.st_ino, self.command.stat().st_ino)
        self.assertEqual(before.st_ctime_ns, self.command.stat().st_ctime_ns)
        self.assertEqual(self.command.read_bytes(), self.previous)
        self.assertEqual(self.alternate.read_bytes(), self.current)
        self.assertEqual(after.st_ino, self.alternate.stat().st_ino)
        self.assertEqual(after.st_mode & 0o777, 0o700)
        self.assertEqual(set(self.folder.iterdir()), {self.command, self.alternate})

    def test_unknown_or_modified_command_never_enables_alternate(self):
        for data in (b"foreign", self.previous[:-1] + b"!", self.current + b"!", b"x" * (1024 * 1024 + 1)):
            self.write(self.command, data)
            with self.assertRaises(ValueError):
                self.install()
            self.assertEqual(self.command.read_bytes(), data)
            self.assertEqual(list(self.folder.iterdir()), [self.command])

    def test_rejects_linked_unsafe_or_nonregular_files_at_either_path(self):
        for path, data in ((self.command, self.previous), (self.alternate, self.current)):
            other = self.home / "other"
            self.write(other, data)
            if path == self.alternate:
                self.write(self.command, self.previous)
            for kind in ("symlink", "hardlink", "fifo", "writable"):
                with self.subTest(path=path.name, kind=kind):
                    if kind == "symlink":
                        path.symlink_to(other)
                    elif kind == "hardlink":
                        os.link(other, path)
                    elif kind == "fifo":
                        os.mkfifo(path, 0o600)
                    else:
                        self.write(path, data)
                        path.chmod(0o722)
                    before = path.lstat()
                    with self.assertRaises(ValueError):
                        self.install()
                    self.assertEqual(before.st_ino, path.lstat().st_ino)
                    self.assertEqual(other.read_bytes(), data)
                    path.unlink()
            if path == self.command:
                self.assertFalse(self.alternate.exists())

    def test_never_overwrites_occupied_alternate_or_changes_permissions(self):
        self.write(self.command, self.previous)
        for data in (self.previous, b"custom", self.current):
            self.write(self.alternate, data)
            self.alternate.chmod(0o600)
            with self.assertRaises(ValueError):
                self.install()
            self.assertEqual(self.command.read_bytes(), self.previous)
            self.assertEqual(self.alternate.read_bytes(), data)
            self.assertEqual(self.alternate.stat().st_mode & 0o777, 0o600)

    def test_concurrent_writer_wins_without_leaving_temporary_file(self):
        self.write(self.command, self.previous)
        publish = terminal.publish

        def race(folder, temp, target):
            self.write(self.alternate, b"mine")
            publish(folder, temp, target)

        with patch.object(terminal, "publish", side_effect=race), self.assertRaises(ValueError):
            self.install()
        self.assertEqual(self.command.read_bytes(), self.previous)
        self.assertEqual(self.alternate.read_bytes(), b"mine")
        self.assertEqual(set(self.folder.iterdir()), {self.command, self.alternate})

    def test_cancel_during_upgrade_cleans_staged_file(self):
        self.write(self.command, self.previous)
        with self.assertRaises(InterruptedError):
            self.install(lambda: bool(list(self.folder.glob(".ps-*"))))
        self.assertEqual(list(self.folder.iterdir()), [self.command])
        self.assertEqual(self.command.read_bytes(), self.previous)


if __name__ == "__main__":
    unittest.main()
