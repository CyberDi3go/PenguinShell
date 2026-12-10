#!/bin/bash
# SOLO PRUEBAS: proot x86_64 que se comporta como en arm64 (el invitado solo usa syscalls *at y
# symlink(2) no existe). Uso: build-proot-x86-arm64emu.sh <salida> <n-parches>
# n-parches = 7, 8, 9 o 10. Usa build-proot-x86.sh para las fuentes.
set -euo pipefail
HERE="$(cd "$(dirname "$0")" && pwd)"; OUT=$(mkdir -p "$1" && cd "$1" && pwd); N=$2
ALL=(proot-android-sigsys proot-quiet-child-signal proot-net-guard proot-link2symlink-names proot-fake-setuid proot-hostname-audit proot-link2symlink-relocatable proot-link2symlink-symlinkat proot-link2symlink-at-calls proot-link2symlink-errno)
TAR="${SRC_CACHE:-/tmp/full20-src}/proot-5.5.0.tar.gz"
echo "287cfb27f58e100b0153006cb352268225bb9ad9d41d9b52ed56d01a22c13e6f  $TAR" | sha256sum -c --quiet -
W="$OUT/src"; rm -rf "$W"; mkdir -p "$W"; tar xzf "$TAR" -C "$W" --strip-components=1
for ((i=0; i<N; i++)); do patch -s -d "$W" -p1 --forward < "$HERE/../patches/${ALL[$i]}.patch"; done
# arm64 no tiene symlink(2): lo que proot convierta a PR_symlink se salta, como en el móvil.
sed -i 's/set_sysnum(tracee, PR_symlink);/set_sysnum(tracee, PR_void);/' "$W/src/extension/link2symlink/link2symlink.c"
# Reescritura legacy -> *at antes de que proot guarde los registros ORIGINAL.
F="$W/src/syscall/syscall.c"
sed -i '/#include "tracee\/mem.h"/r '"$HERE/emu-generic-abi.inc" "$F"
sed -i 's/^\(\s*\)save_current_regs(tracee, ORIGINAL);/\1tl_emu_generic_abi(tracee);\n\1save_current_regs(tracee, ORIGINAL);/' "$F"
sed -i 's/^    (void) push_regs(tracee);/    if (!is_enter_stage) tl_emu_restore(tracee);\n    (void) push_regs(tracee);/' "$F"
printf '\nvoid tl_emu_set_original(Tracee *tracee, Reg reg, word_t value) { REG(tracee, ORIGINAL, reg) = value; }\n' >> "$W/src/tracee/reg.c"
grep -q "tl_emu_generic_abi(tracee);" "$F"; grep -q "tl_emu_restore(tracee);" "$F"
( cd "$W/src" && make proot WITHOUT_PYTHON=1 VERSION=5.5.0 -j"$(nproc)" > "$OUT/make.log" 2>&1 ) || { tail -20 "$OUT/make.log" >&2; exit 1; }
cp "$W/src/proot" "$OUT/proot"; cp "$W/src/loader/loader" "$OUT/loader"; echo "$OUT/proot"
