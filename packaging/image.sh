#!/bin/bash
# SPDX-License-Identifier: GPL-3.0-or-later
set -euo pipefail
cd "$(dirname "$0")/.."
dest=app/src/full/assets
mkdir -p "$dest"
docker build --platform linux/arm64 --pull -t penguin-xfce:local packaging
id=$(docker create --platform linux/arm64 penguin-xfce:local)
trap 'docker rm "$id" >/dev/null' EXIT
docker cp "$id:/usr/share/penguinshell/packages.tsv" packages.tsv
grep -q '^xfwm4' packages.tsv
docker export "$id" | python3 packaging/archive.py "$dest/debian.tgz"
sha256sum "$dest/debian.tgz" packages.tsv
