#!/bin/bash
# `apt install dbus` (postinst: dpkg-statoverride) con --link2symlink en forma arm64.
# Uso: proot-dbus-test.sh <proot-emu-viejo> <proot-emu-nuevo> <loader> <rootfs.tar.gz> (necesita red)
# El viejo falla con «error creating new backup file '/var/lib/dpkg/statoverride-old': Operation not
# permitted» (link() de un fichero inexistente daba EPERM y no ENOENT); el nuevo repara con dpkg --configure -a.
set -uo pipefail
OLD=$(readlink -f "$1"); NEW=$(readlink -f "$2"); L=$(readlink -f "$3"); TAR=$(readlink -f "$4")
T=$(mktemp -d /tmp/l2s-dbus.XXXXXX); trap 'rm -rf "$T"' EXIT
run() { local pb=$1 r=$2; shift 2; PROOT_LOADER="$L" PROOT_NO_SECCOMP=1 timeout 900 "$pb" --kill-on-exit --link2symlink -0 -r "$r" -b /dev -b /proc -b /sys -w /root /usr/bin/env -i PATH=/usr/sbin:/usr/bin:/sbin:/bin HOME=/root TERM=dumb DEBIAN_FRONTEND=noninteractive "$@"; }
mkdir -p "$T/a"; tar xzf "$TAR" -C "$T/a"
run "$OLD" "$T/a" sh -c 'apt-get update -q >/dev/null; apt-get install -y -q dbus' > "$T/1.log" 2>&1 && { echo "FAIL: el viejo no reproduce"; exit 1; }
grep -q "statoverride-old.*Operation not permitted" "$T/1.log" || { tail -5 "$T/1.log"; echo "FAIL: otro error"; exit 1; }
echo "reproducido: $(grep -m1 statoverride-old "$T/1.log")"
run "$NEW" "$T/a" sh -c 'dpkg --configure -a; apt-get -y -q --fix-broken install' > "$T/2.log" 2>&1 || { tail -6 "$T/2.log"; echo "FAIL: no repara"; exit 1; }
out=$(run "$NEW" "$T/a" sh -c 'dpkg --audit && echo audit-ok; dpkg -s dbus | grep -q "ok installed" && echo dbus-ok; getent passwd messagebus | cut -d: -f1; dpkg-statoverride --list | cut -d" " -f1-3; ls /run/dbus 2>&1 | head -1; (ss -ltn 2>/dev/null || true) | wc -l')
echo "$out"; for w in audit-ok dbus-ok messagebus; do echo "$out" | grep -qx "$w" || { echo "FAIL ($w)"; exit 1; }; done
# Sin demonios: policy-rc.d deniega el arranque y no hay ningún dbus-daemon vivo.
run "$NEW" "$T/a" sh -c 'pgrep dbus-daemon >/dev/null && echo RUNNING || echo no-daemon' | grep -qx no-daemon || { echo "FAIL: hay un daemon"; exit 1; }
echo OK
