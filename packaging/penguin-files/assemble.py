#!/usr/bin/env python3
# SPDX-License-Identifier: GPL-3.0-or-later
"""Assemble the unsigned Penguin Shell 36 desktop update locally, using only
the pinned Android build 34. Requires Python 3.11+, Bash and SDK Build Tools 36.0.0.
No source checkout, network access, signing credentials or Gradle required.
"""
import argparse
import hashlib
import os
from pathlib import Path
import shutil
import struct
import subprocess
import tempfile
import zipfile
import zlib

BASE_HASH = 'c26aa9470c23e281f9139885da0fffcece4b475f738169f4fe2ed501c2676231'
PREVIOUS_HASH = '1ada59673904490f785b11146425b96c7efa333a86721088a772d85df0fc95f8'
CERT = '42cbcc8fa5743781b1b4bbbc9b3810c288cda258a328211705879dc7c3d4f3a7'
PACKAGE = 'org.nivoshell.penguinshell.xfce.experimental'
START = 'assets/desk/start-xfce'
MANIFEST = 'AndroidManifest.xml'
ANDROID = 'http://schemas.android.com/apk/res/android'
NONE = 0xffffffff


def check(ok, message):
    if not ok:
        raise ValueError(message)


def sha(path):
    with path.open('rb') as stream:
        return hashlib.file_digest(stream, 'sha256').hexdigest()


def run(*args):
    return subprocess.check_output(args, text=True, env={**os.environ, 'LC_ALL': 'C'})


def verify_signature(tools, apk):
    cert = run(tools/'apksigner', 'verify', '--min-sdk-version', '24', '--verbose', '--print-certs', apk)
    for expected in ('Number of signers: 1', 'Signer #1 certificate SHA-256 digest: ' + CERT,
                     'Verified using v2 scheme (APK Signature Scheme v2): true',
                     'Verified using v3 scheme (APK Signature Scheme v3): true'):
        check(expected in cert.splitlines(), 'Unexpected APK signature')


def verify_metadata(tools, source, target, from_version):
    for mode, pattern, args in (
        ('badging', "versionCode='{}'", ()),
        ('xmltree', 'android:versionCode(0x0101021b)={}', ('--file', MANIFEST)),
    ):
        before = run(tools/'aapt2', 'dump', mode, source, *args)
        after = run(tools/'aapt2', 'dump', mode, target, *args)
        old = pattern.format(from_version)
        check(PACKAGE in before and before.count(old) == 1 and before.replace(old, pattern.format(36)) == after,
              'Unexpected Android manifest difference')


def string_pool(chunk):
    """The pinned aapt2 XML has a single, unstyled UTF-16 string pool."""
    n, styles, flags, start, style_offset = struct.unpack_from('<5I', chunk, 8)
    check(not (styles or flags or style_offset) and 28 + n * 4 == start <= len(chunk), 'AXML pool')
    strings = []
    for i in range(n):
        pos = start + struct.unpack_from('<I', chunk, 28 + i * 4)[0]
        check(pos + 2 <= len(chunk) and pos % 2 == 0, 'AXML string offset')
        chars = struct.unpack_from('<H', chunk, pos)[0]
        end = pos + 2 + chars * 2
        check(chars < 32768 and chunk[end:end+2] == b'\0\0', 'AXML string length')
        strings.append(chunk[pos+2:end].decode('utf-16le'))
    return strings


def manifest36(data, *, from_version=34):
    """Locate only the typed android:versionCode of the manifest root by name,
    namespace and Android resource ID. Reject any other encoding or version.
    """
    check(from_version in (34, 35), 'Unknown source version')
    check(len(data) >= 8 and struct.unpack_from('<HHI', data) == (3, 8, len(data)), 'AXML header')
    parts = []
    pos = 8
    while pos < len(data):
        check(pos + 8 <= len(data), 'AXML chunk header')
        kind, head, size = struct.unpack_from('<HHI', data, pos)
        check(8 <= head <= size and size % 4 == 0 and pos + size <= len(data), 'AXML bounds')
        parts.append((kind, head, pos, data[pos:pos+size]))
        pos += size
    check([p[:2] for p in parts[:4]] == [(1, 28), (384, 8), (256, 16), (258, 16)]
          and parts[-1][:2] == (257, 16), 'AXML structure')
    strings = string_pool(parts[0][3])
    resources = [x[0] for x in struct.iter_unpack('<I', parts[1][3][8:])]
    check(len(resources) <= len(strings) and resources.count(0x0101021b) == 1, 'AXML resource IDs')
    ns = parts[2][3]
    check(len(ns) == 24 and ns[16:] == parts[-1][3][16:], 'AXML namespace')
    prefix, uri = struct.unpack_from('<II', ns, 16)
    check(prefix < len(strings) and strings[prefix] == 'android' and
          uri < len(strings) and strings[uri] == ANDROID, 'AXML Android URI')
    stack = []
    versions = []
    for kind, head, pos, chunk in parts[3:-1]:
        check(head == 16 and len(chunk) >= 24 and kind in (258, 259), 'AXML element')
        namespace, tag = struct.unpack_from('<II', chunk, 16)
        check(namespace == NONE and tag < len(strings), 'AXML tag')
        if kind == 259:
            check(len(chunk) == 24 and stack and stack.pop() == tag, 'AXML nesting')
            continue
        check((not stack) == (strings[tag] == 'manifest') and len(chunk) >= 36, 'AXML root')
        stack.append(tag)
        start, stride, count = struct.unpack_from('<HHH', chunk, 24)
        check((start, stride) == (20, 20) and len(chunk) == 36 + stride * count, 'AXML attributes')
        for i in range(count):
            attr = 36 + i * stride
            ns, key, raw, vsize, reserved, vtype, value = struct.unpack_from('<IIIHBBI', chunk, attr)
            check(ns in (NONE, uri) and key < len(strings) and vsize == 8 and reserved == 0, 'AXML value')
            if strings[key] == 'versionCode':
                check(len(stack) == 1 and ns == uri and key < len(resources) and
                      resources[key] == 0x0101021b and (raw, vtype, value) == (NONE, 16, from_version),
                      f'Expected integer android:versionCode {from_version} on the manifest')
                versions.append(pos + attr + 16)
    check(not stack and len(versions) == 1, 'AXML versionCode count')
    result = bytearray(data)
    struct.pack_into('<I', result, versions[0], 36)
    return bytes(result)


def read_exact(reader, n):
    chunk = reader.read(n)
    check(len(chunk) == n, 'Short ZIP read')
    return chunk


def local_header(reader, info):
    reader.seek(info.header_offset)
    hdr = bytearray(read_exact(reader, 30))
    name_len, extra_len = struct.unpack_from('<HH', hdr, 26)
    check(hdr[:4] == b'PK\x03\x04' and not info.flag_bits
          and struct.unpack_from('<HH', hdr, 6) == (0, info.compress_type)
          and struct.unpack_from('<III', hdr, 14) == (info.CRC, info.compress_size, info.file_size), 'ZIP header')
    name = read_exact(reader, name_len)
    check(name == info.filename.encode('ascii'), 'ZIP filename')
    return hdr + name + read_exact(reader, extra_len)


def rebuild(source, dest, files, directory, changes):
    """Keep local headers, metadata and original compressed payloads. Read only
    the exact entry spans, never the gap occupied by Android's old signature.
    """
    central = bytearray()
    for entry in files:
        header = local_header(source, entry)
        base = len(central)
        record = bytearray(directory[base:base+46+len(entry.filename)])
        check(record[:4] == b'PK\x01\x02' and not entry.extra and not entry.comment
              and record[46:] == entry.filename.encode('ascii'), 'ZIP directory record')
        struct.pack_into('<I', record, 42, dest.tell())
        if entry.filename in changes:
            check(entry.compress_type == zipfile.ZIP_DEFLATED, 'Unexpected compression')
            raw = changes[entry.filename]
            compressor = zlib.compressobj(9, zlib.DEFLATED, -15)
            compressed = compressor.compress(raw) + compressor.flush()
            sizes = struct.pack('<III', zlib.crc32(raw), len(compressed), len(raw))
            header[14:26] = sizes
            record[16:28] = sizes
            dest.write(header)
            dest.write(compressed)
        else:
            dest.write(header)
            left = entry.compress_size
            while left:
                chunk = read_exact(source, min(left, 1024 * 1024))
                dest.write(chunk)
                left -= len(chunk)
        central.extend(record)
    check(len(central) == len(directory), 'Unexpected ZIP metadata')
    offset = dest.tell()
    dest.write(central)
    dest.write(struct.pack('<4s4HIIH', b'PK\x05\x06', 0, 0, len(files), len(files), len(central), offset, 0))


def raw_sha(reader, info):
    local_header(reader, info)
    left = info.compress_size
    digest = hashlib.sha256()
    while left:
        block = read_exact(reader, min(left, 1024 * 1024))
        digest.update(block)
        left -= len(block)
    return digest.digest()


def audit(source, target, changes):
    with zipfile.ZipFile(source) as a, zipfile.ZipFile(target) as b, source.open('rb') as old, target.open('rb') as new:
        check(a.namelist() == b.namelist() and b.testzip() is None, 'ZIP list or CRC')
        for info in a.infolist():
            other = b.getinfo(info.filename)
            check(info.compress_type == other.compress_type, 'ZIP compression changed')
            if info.filename in changes:
                check(b.read(other) == changes[info.filename], 'Replacement failed')
            else:
                check(raw_sha(old, info) == raw_sha(new, other), 'Unexpected change to ' + info.filename)
        check(new.tell() == b.start_dir, 'Unexpected data before central directory')


def assemble(base, start, out, tools):
    check(not os.path.lexists(out), 'Refusing to overwrite an existing output')
    with tempfile.TemporaryDirectory(prefix='.ps36-', dir=out.parent) as temp:
        tmp = Path(temp)
        src, raw, aligned = (tmp / name for name in ('base.apk', 'raw.zip', 'aligned.apk'))
        shutil.copyfile(base, src)
        check(sha(src) == BASE_HASH, 'Unexpected base APK SHA-256')
        verify_signature(tools, src)
        print('Verified build 34 digest and certificate (v2, v3).')
        script = start.read_bytes()
        check(script.startswith(b'#!/bin/bash\n') and b'\x00' not in script and
              len(script) <= 2 * 1024 * 1024, 'Invalid desktop startup script')
        subprocess.run(['/bin/bash', '--noprofile', '--norc', '-n'], input=script, env={'LC_ALL': 'C'}, check=True)
        with zipfile.ZipFile(src) as z, src.open('rb') as reader, raw.open('xb') as writer:
            files = z.infolist()
            check(len(files) == len(set(z.namelist())) == 153 and not z.comment, 'Wrong APK structure')
            check(z.read(START) != script, 'No desktop changes')
            changes = {START: script, MANIFEST: manifest36(z.read(MANIFEST))}
            reader.seek(z.start_dir)
            central = read_exact(reader, src.stat().st_size - z.start_dir - 22)
            rebuild(reader, writer, files, central, changes)
        run(tools/'zipalign', '-P', '16', '4', raw, aligned)
        run(tools/'zipalign', '-c', '-P', '16', '4', aligned)
        audit(src, aligned, changes)
        print('Verified 153 ZIP entries, 151 original compressed payloads and 16 KiB alignment.')
        verify_metadata(tools, src, aligned, 34)
        print('Verified manifest and badging. Only versionCode changed from 34 to 36.')
        print('Unsigned APK SHA-256', sha(aligned))
        os.link(aligned, out)  # Atomic no-clobber publication in the same directory.


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    for name in ('base', 'start', 'out'):
        parser.add_argument('--' + name, type=Path, required=True)
    args = parser.parse_args()
    tools = Path(os.environ['ANDROID_HOME'])/'build-tools'/'36.0.0'
    assemble(args.base, args.start, args.out, tools)


if __name__ == '__main__':
    main()
