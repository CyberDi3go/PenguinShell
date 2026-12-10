#!/bin/bash
# el fallo de arm64 («error creating hard link './usr/bin/perlthanks'») y su reparación.
# arm64 no tiene symlink(2); proot anterior convertía linkat() en symlink() y la llamada se saltaba.
# En x86_64 se emula con un proot de 7 parches en el que link/linkat -> PR_void (SYSCALL_AVOIDER).
# Uso: proot-l2s-arm64emu-test.sh <proot-emulado> <proot-nuevo> <loader> <rootfs.tar.gz> (necesita red: apt)
# 1) con el emulado, la instalación de los paquetes opcionales del launcher (EXTRAS) falla como en el móvil;
# 2) se mueve el rootfs (migración a distros/<id>); 3) con el nuevo, el guion EXTRAS 
# (dpkg --configure -a; update; --fix-broken install; install) termina bien y perl queda sano.
set -uo pipefail
EMU=$(readlink -f "$1"); NEW=$(readlink -f "$2"); L=$(readlink -f "$3"); TAR=$(readlink -f "$4")
T=$(mktemp -d /tmp/l2s-a64.XXXXXX); trap 'rm -rf "$T"' EXIT
run() { local pb=$1 r=$2; shift 2; PROOT_LOADER="$L" PROOT_NO_SECCOMP=1 timeout 900 "$pb" --kill-on-exit --link2symlink -0 -r "$r" -b /dev -b /proc -b /sys -w /root /usr/bin/env -i PATH=/usr/sbin:/usr/bin:/sbin:/bin HOME=/root TERM=dumb "$@"; }
EXTRAS='DEBIAN_FRONTEND=noninteractive apt-get update -q && DEBIAN_FRONTEND=noninteractive apt-get install -y -q --no-install-recommends bash-completion procps libterm-readline-gnu-perl'
FIXED='DEBIAN_FRONTEND=noninteractive dpkg --configure -a; DEBIAN_FRONTEND=noninteractive apt-get update -q && DEBIAN_FRONTEND=noninteractive apt-get -y -q --fix-broken install && DEBIAN_FRONTEND=noninteractive apt-get install -y -q --no-install-recommends bash-completion procps libterm-readline-gnu-perl'
mkdir -p "$T/a/rootfs"; tar xzf "$TAR" -C "$T/a/rootfs"
if run "$EMU" "$T/a/rootfs" /bin/sh -c "$EXTRAS" > "$T/1.log" 2>&1; then echo "FAIL: el emulado no reproduce el fallo"; exit 1; fi
grep -q "error creating hard link './usr/bin/perlthanks'" "$T/1.log" || { tail -5 "$T/1.log"; echo "FAIL: otro error"; exit 1; }
echo "reproducido: $(grep -m1 "error creating hard link" "$T/1.log")"
run "$EMU" "$T/a/rootfs" /bin/sh -c 'DEBIAN_FRONTEND=noninteractive apt-get -y -q --fix-broken install' > "$T/1b.log" 2>&1 && { echo "FAIL: fix-broken no falla con el emulado"; exit 1; }
mkdir -p "$T/b/distros/debian"; mv "$T/a/rootfs" "$T/b/distros/debian/rootfs"; R="$T/b/distros/debian/rootfs"
run "$NEW" "$R" /bin/sh -c "$FIXED" > "$T/2.log" 2>&1 || { tail -8 "$T/2.log"; echo "FAIL: el guion no repara"; exit 1; }
out=$(run "$NEW" "$R" sh -c 'stat -c "%h" /usr/bin/perlthanks /usr/bin/perlbug; cmp /usr/bin/perlthanks /usr/bin/perlbug && echo same; dpkg --audit && echo audit-ok; perl -MTerm::ReadLine -e "print qq(perl-ok\n)"; dpkg -s libterm-readline-gnu-perl | grep -q "ok installed"; cd /tmp && echo x > f && ln f g && rm f && cat g')
echo "$out"
for w in same audit-ok perl-ok; do echo "$out" | grep -qx "$w" || { echo "FAIL ($w)"; exit 1; }; done
[ "$(echo "$out" | head -2 | tr -d '\n')" = 22 ] || { echo "FAIL (enlaces)"; exit 1; }
echo OK
