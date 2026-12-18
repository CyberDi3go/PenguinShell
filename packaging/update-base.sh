#!/bin/bash
# SPDX-License-Identifier: GPL-3.0-or-later
# Input is the verified, unconfigured Debian image from RC1/RC2.
set -euo pipefail
cd "$(dirname "$0")/.."
dest=app/src/full/assets
image=$dest/debian.tgz
echo "eae37b693987b78d3a3220b2c24f08bd8aea5d2dd91c228c8c29c730a1dc3bb0  $image" | sha256sum --check
docker import "$image" penguin-xfce:base
id=$(docker create -i --platform linux/arm64 penguin-xfce:base /bin/bash -es)
trap 'docker rm "$id" >/dev/null' EXIT
docker start -ai "$id" <<'GUEST'
set -eu
export DEBIAN_FRONTEND=noninteractive
sed -i 's|http://deb.debian.org|https://deb.debian.org|g;s|http://security.debian.org|https://deb.debian.org|g' /etc/apt/sources.list.d/debian.sources
apt-get -o Acquire::Languages=none -o APT::Update::Error-Mode=any update
apt-get install --only-upgrade --no-install-recommends -y passwd login.defs
for name in passwd login.defs; do
    dpkg --compare-versions "$(dpkg-query -W -f='${Version}' "$name")" ge '1:4.17.5-0+deb13u1'
done
dpkg-query -W -f='${binary:Package}\t${Version}\t${source:Package}\t${source:Version}\n' >/usr/share/penguinshell/packages.tsv
apt-get clean
rm -rf /var/lib/apt/lists/* /var/cache/debconf/*-old /var/lib/systemd/random-seed
rm -f /etc/machine-id /var/lib/dbus/machine-id
find /var/log -type f -delete
GUEST
docker cp "$id:/usr/share/penguinshell/packages.tsv" packages.tsv
grep -E '^(passwd|login.defs)\s' packages.tsv
docker export "$id" | python3 packaging/archive.py "$image"
sha256sum "$image" packages.tsv
