#!/bin/bash
# Compila proot v5.5.0 + los 10 parches de native/patches/ (los del freeze) para x86_64, SOLO para probar en un PC.
# Verifica la SHA-256 del tarball oficial y de cada parche (las mismas que build-native.sh).
# Uso: build-proot-x86.sh [carpeta-de-salida]   (deja proot y loader en la carpeta; por defecto /tmp/proot-x86-build)
set -euo pipefail
HERE="$(cd "$(dirname "$0")" && pwd)"; PATCHES="$HERE/../patches"
OUT=$(mkdir -p "${1:-/tmp/proot-x86-build}" && cd "${1:-/tmp/proot-x86-build}" && pwd)
SRC_CACHE="${SRC_CACHE:-/tmp/full20-src}"; TAR="$SRC_CACHE/proot-5.5.0.tar.gz"
TAR_SHA=287cfb27f58e100b0153006cb352268225bb9ad9d41d9b52ed56d01a22c13e6f
mkdir -p "$SRC_CACHE"
[ -f "$TAR" ] || curl -fsSL --proto '=https' --tlsv1.2 -o "$TAR" https://github.com/proot-me/proot/archive/refs/tags/v5.5.0.tar.gz
echo "$TAR_SHA  $TAR" | sha256sum -c --quiet - || { echo "SHA-256 incorrecta: $TAR" >&2; exit 1; }
# Las SHA de los parches se leen de build-native.sh: una sola fuente de verdad.
declare -A SHA
while read -r k v; do SHA[$k]=$v; done < <(sed -n 's/^PROOT_PATCH\([0-9]*\)_SHA256=\(.*\)$/\1 \2/p' "$HERE/../build-native.sh"; sed -n 's/^PROOT_PATCH_SHA256=\(.*\)$/1 \1/p' "$HERE/../build-native.sh")
W="$OUT/src"; rm -rf "$W"; mkdir -p "$W"; tar xzf "$TAR" -C "$W" --strip-components=1
i=0
for p in proot-android-sigsys proot-quiet-child-signal proot-net-guard proot-link2symlink-names proot-fake-setuid proot-hostname-audit proot-link2symlink-relocatable proot-link2symlink-symlinkat proot-link2symlink-at-calls proot-link2symlink-errno; do
  i=$((i+1)); f="$PATCHES/$p.patch"
  want=${SHA[$i]:-}; [ -n "$want" ] || { echo "falta la SHA del parche $i en build-native.sh" >&2; exit 1; }
  echo "$want  $f" | sha256sum -c --quiet - || { echo "SHA-256 incorrecta: $f" >&2; exit 1; }
  patch -d "$W" -p1 --no-backup-if-mismatch --forward < "$f" > "$OUT/patch-$i.log" || { cat "$OUT/patch-$i.log" >&2; exit 1; }
done
( cd "$W/src" && make proot WITHOUT_PYTHON=1 VERSION=5.5.0 -j"$(nproc)" > "$OUT/make.log" 2>&1 ) || { tail -20 "$OUT/make.log" >&2; exit 1; }
cp "$W/src/proot" "$OUT/proot"; cp "$W/src/loader/loader" "$OUT/loader"
sha256sum "$OUT/proot" "$OUT/loader"
