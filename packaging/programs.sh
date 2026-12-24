#!/bin/bash
# SPDX-License-Identifier: GPL-3.0-or-later
# Collect the sound and browser packages that are added to the image of Debian.
# It works out what packaging/packages.tsv lacks, downloads it with the keys and
# the sources of the image, and leaves one plain archive for the app.
#   bash packaging/programs.sh app/src/full/assets/debian.tgz
set -euo pipefail
cd "$(dirname "$0")/.."
image=$(realpath "${1:-app/src/full/assets/debian.tgz}")
out=$PWD/app/src/full/assets/programs.tar
names=()
while read -ra words; do names+=("${words[@]}"); done < <(sed -nE 's/^ *(sound|browser)\) names=\((.*)\) ;;/\2/p' app/src/full/assets/desk/programs-xfce)
(( ${#names[@]} >= 8 ))
work=$(mktemp -d)
trap 'rm -rf -- "$work"' EXIT
mkdir -p "$work/root" "$work/lists/partial" "$work/cache/archives/partial" "$work/out"
tar -xzf "$image" -C "$work/root" var/lib/dpkg/status usr/share/keyrings/debian-archive-keyring.pgp
key=$work/root/usr/share/keyrings/debian-archive-keyring.pgp
# Older versions of apt only know this kind of file by another name.
cp "$key" "$work/debian.gpg"
for suite in 'debian trixie' 'debian trixie-updates' 'debian-security trixie-security'; do
    echo "deb [arch=arm64 signed-by=$work/debian.gpg] https://deb.debian.org/$suite main"
    echo "deb-src [signed-by=$work/debian.gpg] https://deb.debian.org/$suite main"
done >"$work/sources.list"
cat >"$work/apt.conf" <<CONF
APT::Architecture "arm64";
APT::Architectures { "arm64"; };
APT::Install-Recommends "false";
APT::Sandbox::User "$(id -un)";
Acquire::Languages "none";
Dir::State "$work";
Dir::State::status "$work/root/var/lib/dpkg/status";
Dir::State::lists "$work/lists";
Dir::Cache "$work/cache";
Dir::Etc::sourcelist "$work/sources.list";
Dir::Etc::sourceparts "/dev/null";
Debug::NoLocking "true";
CONF
export APT_CONFIG=$work/apt.conf
# Plain lists, also where a container keeps them compressed.
apt-get -q -o Acquire::GzipIndexes=false update
apt-get -q -y --download-only --no-remove install "${names[@]}"
for file in "$work"/cache/archives/*.deb; do
    # Plain names: neither the version with its signs nor the architecture.
    cp "$file" "$work/out/$(dpkg-deb -f "$file" Package).deb"
done
cd "$work/out"
APT_CONFIG= apt-ftparchive packages . | sed 's@^Filename: \./@Filename: @' >Packages
[[ $(grep -c ^Package: Packages) == "$(ls -- *.deb | wc -l)" ]]
tar --format=ustar --sort=name --mtime=@0 --owner=0 --group=0 --numeric-owner -cf "$out" Packages *.deb
(cd "$OLDPWD" && sha256sum "app/src/full/assets/programs.tar" | cut -d' ' -f1 >app/src/full/assets/programs.tar.sha256)
cd "$OLDPWD"
# What it holds, and where Debian keeps the source code of each package.
python3 -I - "$work" packaging <<'PY'
import sys
from pathlib import Path
work, to = map(Path, sys.argv[1:])
def records(text):
    for block in text.split('\n\n'):
        fields, key = {}, None
        for line in block.splitlines():
            if line[:1] in ' \t': fields[key] += '\n' + line.strip()
            elif ':' in line:
                key, value = line.split(':', 1)
                fields[key] = value.strip()
        if fields: yield fields
wanted, rows = set(), []
for r in records((work/'out/Packages').read_text()):
    source, _, version = r.get('Source', r['Package']).partition(' ')
    version = version.strip('()') or r['Version']
    wanted.add((source, version))
    rows.append((r['Package'], r['Version'], source, version, r['SHA256']))
(to/'programs.tsv').write_text(''.join('\t'.join(r) + '\n' for r in sorted(rows)))
found = {}
for index in sorted((work/'lists').glob('*_Sources')):
    base = 'https://deb.debian.org/' + ('debian-security' if 'debian-security' in index.name else 'debian')
    for r in records(index.read_text()):
        name = r['Package'], r['Version']
        if name in wanted and name not in found:
            found[name] = [(*name, sha, size, f"{base}/{r['Directory']}/{file}")
                           for sha, size, file in (l.split() for l in r['Checksums-Sha256'].split('\n') if l)]
if wanted - set(found): sys.exit(f'Without source: {sorted(wanted - set(found))}')
(to/'program-sources.tsv').write_text(''.join('\t'.join(f) + '\n' for n in sorted(found) for f in found[n]))
print(len(rows), 'packages,', len(found), 'sources')
PY
ls -l "$out"
