# SPDX-License-Identifier: GPL-3.0-or-later
"""Local checks. Set PS_BASE_APK and ANDROID_HOME, optionally PS_PREVIOUS_APK for 35."""
import hashlib
import io
import os
from pathlib import Path
import struct
import sys
import tempfile
import unittest
import zipfile

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))
try:
    import assemble as a
    import check_apk
finally:
    sys.path.pop(0)


class AssemblyTest(unittest.TestCase):
    def test_short_input_refused(self):
        for data in (b'', b'PK', bytes(8), struct.pack('<HHIHHI', 3, 8, 16, 1, 28, 12)):
            with self.assertRaises(ValueError):
                a.manifest36(data)

    def test_wrong_base_or_existing_destination_refused(self):
        with tempfile.TemporaryDirectory() as root:
            tmp = Path(root)
            base = tmp/'dummy'
            base.write_bytes(b'Not a Penguin Shell package')
            target = tmp/'output.apk'
            with self.assertRaisesRegex(ValueError, 'base APK SHA-256'):
                a.assemble(base, base, target, tmp)
            self.assertFalse(target.exists())
            target.write_bytes(b'unrelated file')
            with self.assertRaisesRegex(ValueError, 'overwrite'):
                a.assemble(base, base, target, tmp)
            self.assertEqual(target.read_bytes(), b'unrelated file')


@unittest.skipUnless(os.environ.get('PS_BASE_APK') and os.environ.get('ANDROID_HOME'),
                     'Set PS_BASE_APK to the signed Experimental build 34 and ANDROID_HOME to the SDK')
class Base34Test(unittest.TestCase):
    @classmethod
    def setUpClass(cls):
        cls.base = Path(os.environ['PS_BASE_APK'])
        if a.sha(cls.base) != a.BASE_HASH:
            raise ValueError('Wrong base for local tests')
        with zipfile.ZipFile(cls.base) as z:
            cls.xml = z.read(a.MANIFEST)
            cls.script = z.read(a.START)

    def test_strict_manifest_version(self):
        new = a.manifest36(self.xml)
        changes = [(i, f, t) for i, (f, t) in enumerate(zip(self.xml, new)) if f != t]
        self.assertEqual(len(new), len(self.xml))
        self.assertEqual(changes, [(4020, 34, 36)])
        with self.assertRaises(ValueError):
            a.manifest36(new)
        for offset in (0, 4, 8, 12, 16, 3944, 3968, 3984, 3992, 4004, 4008, 4012, 4016, 4019):
            broken = bytearray(self.xml)
            broken[offset] ^= 1
            with self.subTest(offset=offset), self.assertRaises(ValueError):
                a.manifest36(bytes(broken))
        # A matching name alone cannot identify android:versionCode.
        bad_id = self.xml.replace(struct.pack('<I', 0x0101021b), struct.pack('<I', 0x0101021c))
        with self.assertRaises(ValueError):
            a.manifest36(bad_id)

    def test_build_35_is_for_comparison_only(self):
        xml35 = bytearray(self.xml)
        struct.pack_into('<I', xml35, 4020, 35)
        self.assertEqual(a.manifest36(bytes(xml35), from_version=35), a.manifest36(self.xml))
        with self.assertRaises(ValueError):
            a.manifest36(bytes(xml35))
        for version in (33, 35, 36):
            with self.subTest(version=version), self.assertRaises(ValueError):
                a.manifest36(self.xml, from_version=version)
        with self.assertRaisesRegex(ValueError, 'previous APK SHA-256'):
            check_apk.verify(self.base, self.base, previous=self.base)

    def test_comparison_rejects_replaced_payloads_and_unchanged_launcher(self):
        def archive(xml, script, payload=b'original'):
            data = io.BytesIO()
            with zipfile.ZipFile(data, 'w') as package:
                package.writestr(a.MANIFEST, xml)
                package.writestr(a.START, script)
                package.writestr('classes.dex', payload)
                for i in range(150):
                    package.writestr(f'assets/test-{i}', b'test')
            return data

        xml35 = bytearray(self.xml)
        struct.pack_into('<I', xml35, 4020, 35)
        source = archive(xml35, b'previous script')
        xml36 = a.manifest36(self.xml)
        for expected, target in (
            ('classes.dex', archive(xml36, b'new script', b'changed')),
            ('Unexpected manifest', archive(xml35, b'new script')),
            ('Missing desktop changes', archive(xml36, b'previous script')),
        ):
            with self.subTest(expected=expected), self.assertRaisesRegex(ValueError, expected):
                check_apk.compare_entries(source, target, 35)

    def test_assemble_only_two_changes_and_repeatable_digest(self):
        tools = Path(os.environ['ANDROID_HOME'])/'build-tools'/'36.0.0'
        with tempfile.TemporaryDirectory() as root:
            tmp = Path(root)
            start = tmp/'start-xfce'
            start.write_bytes(self.script + b'\n# Offline assembly self-test\n')
            digests = []
            for name in ('one.apk', 'two.apk'):
                target = tmp/name
                a.assemble(self.base, start, target, tools)
                digests.append(a.sha(target))
            self.assertEqual(digests[0], digests[1])
            with zipfile.ZipFile(self.base) as old, zipfile.ZipFile(tmp/'two.apk') as new:
                self.assertEqual(old.namelist(), new.namelist())
                edits = set()
                for name in old.namelist():
                    with old.open(name) as f, new.open(name) as g:
                        if hashlib.file_digest(f, 'sha256').digest() != hashlib.file_digest(g, 'sha256').digest():
                            edits.add(name)
                self.assertEqual(edits, {a.MANIFEST, a.START})
                self.assertEqual(new.read(a.START), start.read_bytes())
                self.assertEqual(new.read(a.MANIFEST), a.manifest36(self.xml))
            self.assertEqual(check_apk.compare_entries(self.base, target, 34), start.read_bytes())
            if os.environ.get('PS_PREVIOUS_APK'):
                previous = Path(os.environ['PS_PREVIOUS_APK'])
                self.assertEqual(a.sha(previous), a.PREVIOUS_HASH)
                a.verify_signature(tools, previous)
                a.verify_metadata(tools, previous, target, 35)
                self.assertEqual(check_apk.compare_entries(previous, target, 35), start.read_bytes())


if __name__ == '__main__':
    unittest.main()
