#!/bin/bash
# SPDX-License-Identifier: GPL-3.0-or-later
# SHA256 from Debian's signed trixie InRelease (2026-11-21). Names only.
set -euo pipefail
export LC_ALL=C
cd "$(dirname "$0")/.."
dest=app/src/full/assets/packages-arm64.txt
tmp=$(mktemp -d)
trap 'rm -rf -- "$tmp"' EXIT
hash=5b9a010e6730e4019e90fcb81c92ad59f061955890d691b7d111637d3f8d3dab
if [[ $# == 1 ]]; then
    cp -- "$1" "$tmp/Packages.xz"
else
    curl -fsSL --proto '=https' --retry 2 -o "$tmp/Packages.xz" \
        "https://deb.debian.org/debian/dists/trixie/main/binary-arm64/by-hash/SHA256/$hash"
fi
echo "$hash  $tmp/Packages.xz" | sha256sum -c -
xz -dc "$tmp/Packages.xz" | awk '/^Package: [a-z0-9][a-z0-9.+-]+$/ {print $2}' | sort -u > "$tmp/list"
grep -qx libreoffice-writer "$tmp/list"
wc -l "$tmp/list"
mv "$tmp/list" "$dest"
