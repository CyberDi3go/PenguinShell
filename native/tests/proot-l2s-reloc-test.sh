#!/bin/bash
# enlaces duros de dpkg (perl: perlthanks = perlbug) con --link2symlink y un rootfs MOVIDO.
# Uso: proot-l2s-reloc-test.sh <proot> <loader> <rootfs.tar.gz> <perl-viejo.deb> <perl-nuevo.deb> [proot-viejo]
# Con [proot-viejo] la primera instalación la hace él (enlaces absolutos de antes) y la actualización el nuevo.
# Pasa si: tras mover el rootfs, dpkg -i del perl nuevo termina bien, perlthanks y perlbug son el mismo
# fichero (2 enlaces) y dpkg --audit no se queja. Todo en una carpeta temporal; no toca nada fuera.
set -euo pipefail
P=$(readlink -f "$1"); L=$(readlink -f "$2"); TAR=$(readlink -f "$3"); OLD=$(readlink -f "$4"); NEW=$(readlink -f "$5"); P0=$(readlink -f "${6:-$1}")
T=$(mktemp -d /tmp/l2s-reloc.XXXXXX); trap 'rm -rf "$T"' EXIT
run() { local pb=$1 r=$2; shift 2; PROOT_LOADER="$L" PROOT_NO_SECCOMP=1 timeout 300 "$pb" --kill-on-exit --link2symlink -0 -r "$r" -b /dev -b /proc -b /sys -w /root /usr/bin/env -i PATH=/usr/sbin:/usr/bin:/sbin:/bin HOME=/root TERM=dumb "$@"; }
mkdir -p "$T/a/rootfs"; tar xzf "$TAR" -C "$T/a/rootfs"; cp "$OLD" "$T/a/rootfs/tmp/old.deb"; cp "$NEW" "$T/a/rootfs/tmp/new.deb"
run "$P0" "$T/a/rootfs" dpkg --force-depends -i /tmp/old.deb > "$T/1.log" 2>&1 || { cat "$T/1.log"; echo "FAIL instalación inicial"; exit 1; }
mkdir -p "$T/b/distros/debian"; mv "$T/a/rootfs" "$T/b/distros/debian/rootfs"; R="$T/b/distros/debian/rootfs"
run "$P" "$R" dpkg --force-depends -i /tmp/new.deb > "$T/2.log" 2>&1 || { tail -5 "$T/2.log"; echo "FAIL actualización tras mover"; exit 1; }
out=$(run "$P" "$R" sh -c 'stat -c "%h %s" /usr/bin/perlthanks /usr/bin/perlbug; cmp /usr/bin/perlthanks /usr/bin/perlbug && echo same; dpkg --audit && echo audit-ok')
echo "$out"
echo "$out" | grep -q '^2 ' && echo "$out" | grep -q same && echo "$out" | grep -q audit-ok || { echo FAIL; exit 1; }
# Los enlaces nuevos son relativos: se mueve otra vez y sigue igual.
mv "$R" "$T/moved"; run "$P" "$T/moved" cmp /usr/bin/perlthanks /usr/bin/perlbug || { echo "FAIL tras el segundo movimiento"; exit 1; }
echo OK
