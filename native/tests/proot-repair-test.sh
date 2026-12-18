#!/bin/bash
# Daña un rootfs con el proot VIEJO (v5.5.0 sin el parche l2s) y comprueba que el parcheado + l2s-repair.sh lo recuperan.
# Uso: proot-repair-test.sh <proot-viejo> <loader-viejo> <proot-nuevo> <loader-nuevo> <rootfs.tar.gz> [carpeta]
set -u
HERE="$(cd "$(dirname "$0")" && pwd)"
OP=$(readlink -f "$1"); OL=$(readlink -f "$2"); NP=$(readlink -f "$3"); NL=$(readlink -f "$4"); TAR=$(readlink -f "$5"); W=$(readlink -f "${6:-/tmp/proot-repair-test}")
R="$W/rootfs"; mkdir -p "$W/tmp"; fails=0
chk() { if [ "$2" = "$3" ]; then echo "PASS  $1"; else echo "FAIL  $1 ($2)"; fails=$((fails+1)); fi; }
gp() { local P=$1 L=$2; shift 2; PROOT_LOADER=$L PROOT_TMP_DIR=$W/tmp "$P" --kill-on-exit --link2symlink -0 -r "$R" -b /dev -b /proc -b /sys -w /root \
  /usr/bin/env -i HOME=/root TERM=xterm LANG=C.UTF-8 DEBIAN_FRONTEND=noninteractive PATH=/usr/local/sbin:/usr/local/bin:/usr/sbin:/usr/bin:/sbin:/bin "$@"; }
rm -rf "$R"; mkdir -p "$R"; tar -xpzf "$TAR" --no-same-owner -C "$R" || exit 2
echo "== daño con el proot viejo (alta: apt install sudo, y useradd/userdel)"
gp "$OP" "$OL" /bin/sh -c 'apt-get update -q >/dev/null 2>&1; apt-get install -y -q --no-install-recommends sudo ca-certificates >/dev/null 2>&1; useradd -m x1 >/dev/null 2>&1; useradd -m x2 >/dev/null 2>&1; userdel -r x1 >/dev/null 2>&1; true'
[ -L "$R/var/lib/dpkg/status" ] && [ ! -e "$R/var/lib/dpkg/status" ] && echo "dañado: /var/lib/dpkg/status es un enlace colgante" || echo "AVISO: no se reprodujo el daño de dpkg"
echo "orfanos en /etc antes: $(ls -A "$R/etc" | grep -cE '\.lock$|\.l2s\.|\.[0-9]{6}$')"
out=$(gp "$NP" "$NL" apt-get install -y -q --no-install-recommends bash-completion 2>&1 | tail -1)
echo "apt con el proot nuevo SIN reparar: $out"
echo "== reparación"
sh "$HERE/l2s-repair.sh" "$R"
chk "dpkg status válido tras reparar" "$(grep -c '^Package: dpkg$' "$R/var/lib/dpkg/status")" 1
out=$(gp "$NP" "$NL" /bin/sh -c 'dpkg --configure -a; echo cfg=$?; apt-get update -q >/dev/null 2>&1; apt-get install -y -q --no-install-recommends sudo bash-completion procps 2>&1 | tail -2; dpkg --audit; echo audit=$?; dpkg -l sudo procps bash-completion | grep -c ^ii; useradd -m x3; echo useradd=$?; userdel -rf x2; userdel -rf x3; echo userdel=$?' 2>&1)
case "$out" in *cfg=0*audit=0*3*useradd=0*userdel=0*) echo "PASS  dpkg --configure -a, apt install sudo bash-completion procps, useradd/userdel";; *) echo "FAIL  tras reparar: $out"; fails=$((fails+1));; esac
chk "sin .lock ni .l2s huérfanos en /etc" "$(ls -A "$R/etc" | grep -E '\.lock$|\.l2s\.|\.[0-9]{6}$' | grep -v '^\.pwd\.lock$' | tr '\n' ' ')" ""
chk "reparar otra vez no cambia nada" "$(sh "$HERE/l2s-repair.sh" "$R")" "l2s-repair: nada que reparar"

echo "== escape: var/lib/dpkg y etc como enlaces absolutos que apuntan fuera del rootfs"
# Árbol mínimo: componentes reales salvo el que se sustituye por un enlace absoluto.
sum_of() { (cd "$1" && find . -type f -print0 | sort -z | xargs -0 sha256sum); }
escape_case() {
  local name=$1 rel=$2 parent=$3
  local T="$W/escape-$name" OUT="$W/outside-$name" MARK="MARK-$name-$$"
  rm -rf "$T" "$OUT"
  mkdir -p "$T/var/lib/dpkg" "$T/etc" "$OUT"
  printf '%s\n' "$MARK" > "$OUT/marker"
  printf 'secret-%s\n' "$name" > "$OUT/status-new"
  printf 'x\n' > "$OUT/passwd.lock"
  # El padre del componente (var/lib o la raíz) es un directorio real; el componente es el enlace.
  rm -rf "$T/$rel"
  ln -s "$OUT" "$T/$rel"
  before=$(sum_of "$OUT")

  out=$(sh "$HERE/l2s-repair.sh" "$T" 2>&1)
  rc=$?

  after=$(sum_of "$OUT")
  chk "escape $name: código 3" "$rc" 3
  case "$out" in *"no es un directorio real"*) echo "PASS  escape $name: aviso de directorio";; *) echo "FAIL  escape $name: aviso ($out)"; fails=$((fails+1));; esac
  chk "escape $name: nada tocado fuera" "$after" "$before"
  [ -L "$T/$rel" ] && [ "$(readlink -- "$T/$rel")" = "$OUT" ] && echo "PASS  escape $name: el enlace del rootfs sigue igual" || { echo "FAIL  escape $name: el enlace del rootfs cambió"; fails=$((fails+1)); }
}
escape_case dpkg "var/lib/dpkg" "var/lib"
escape_case etc etc ""
# status-new como enlace a un fichero de fuera (los directorios sí son reales).
T="$W/escape-src"; OUT="$W/outside-src"; rm -rf "$T" "$OUT"
mkdir -p "$T/var/lib/dpkg" "$T/etc" "$OUT"
# Una base creíble (dpkg + 30 paquetes) detrás de un enlace: no debe usarse de fuente.
{ echo "Package: dpkg"; echo "Status: install ok installed"; echo
  i=1; while [ $i -le 30 ]; do echo "Package: p$i"; echo "Status: install ok installed"; echo; i=$((i+1)); done
} > "$OUT/evil-status"
ln -s "$OUT/evil-status" "$T/var/lib/dpkg/status-new"
before=$(sum_of "$OUT")
out=$(sh "$HERE/l2s-repair.sh" "$T" 2>&1)
rc=$?
after=$(sum_of "$OUT")
chk "escape status-new enlace: código 3" "$rc" 3
[ ! -e "$T/var/lib/dpkg/status" ] && [ -L "$T/var/lib/dpkg/status-new" ] && echo "PASS  escape status-new enlace: no se usó de fuente" || { echo "FAIL  escape status-new enlace: se tocó el rootfs"; fails=$((fails+1)); }
chk "escape status-new enlace: nada tocado fuera" "$after" "$before"

echo "== resultado: $fails fallos"; [ $fails = 0 ]
