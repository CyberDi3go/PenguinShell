#!/usr/bin/env bash
# SPDX-License-Identifier: GPL-3.0-or-later
set -euo pipefail
cd "$(dirname "$0")"
test -s app/src/full/assets/debian.tgz || { echo "Ejecuta bash packaging/image.sh en ARM64 o consulta BUILD.md" >&2; exit 1; }
sha256sum --check packaging/native.sha256
./gradlew --no-daemon :app:assembleFullDebug "$@"
ls -lh app/build/outputs/apk/full/debug/*.apk
