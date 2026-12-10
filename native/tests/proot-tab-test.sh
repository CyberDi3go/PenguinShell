#!/bin/bash
# TAB con la línea entera (`__tl_k l`) contra bash REAL dentro de proot con un rootfs Debian.
# Uso: proot-tab-test.sh <proot> <loader> <rootfs.tar.gz> <tab-functions.sh> (necesita red: apt)
# tab-functions.sh = ShellScripts.FUNCTIONS (lo escribe TabTest en app/build/tab-functions.sh).
# Pasa si: «sudo apt install pyth» da python3…, «apt install zzzz» nada, «git che» da checkout,
# «sudo apt remove» y «apt show» dan nombres, y una línea con comillas/$() no ejecuta nada.
set -uo pipefail
P=$(readlink -f "$1"); L=$(readlink -f "$2"); TAR=$(readlink -f "$3"); FN=$(readlink -f "$4")
T=$(mktemp -d /tmp/tl-tab.XXXXXX); trap 'rm -rf "$T"' EXIT
mkdir -p "$T/r"; tar xzf "$TAR" -C "$T/r"; cp "$FN" "$T/r/tmp/fn.sh"
run() { PROOT_LOADER="$L" PROOT_NO_SECCOMP=1 timeout 900 "$P" --kill-on-exit --link2symlink -0 -r "$T/r" -b /dev -b /proc -b /sys -w /root /usr/bin/env -i PATH=/usr/sbin:/usr/bin:/sbin:/bin HOME=/root TERM=dumb DEBIAN_FRONTEND=noninteractive "$@"; }
run sh -c 'apt-get update -q >/dev/null && apt-get install -y -q --no-install-recommends bash-completion git sudo >/dev/null' > "$T/i.log" 2>&1 || { tail -5 "$T/i.log"; echo "FAIL instalación"; exit 1; }
q() { # q "<línea>" -> candidatos, uno por línea (decodifica la marca OSC de __tl_k l)
  local b; b=$(printf %s "$1" | base64 -w0)
  run bash --norc --noprofile -c ". /tmp/fn.sh; __tl_n=n; ${3:-}__tl_k l $b" 2>/dev/null </dev/null | python3 -c '
import sys,re,base64
d=sys.stdin.buffer.read().decode("latin1"); m=re.search(r"\x1b\]6973;n;c;([A-Za-z0-9+/=]*)\x07",d)
if not m: print("<<sin marca>>"); sys.exit()
for x in base64.b64decode(m.group(1)).split(b"\0"):
    if x: print(x.decode("utf8","replace"))'
}
fail() { echo "FAIL: $*"; exit 1; }
t0=$(date +%s.%N)
a=$(q "sudo apt install pyth"); echo "$a" | grep -qx "<<sin marca>>" && fail "sin marca"
echo "$a" | grep -q '^python' || fail "pyth -> $(echo "$a" | head -3 | tr '\n' ' ')"
echo "pyth: $(echo "$a" | wc -l) filas (python…; $(echo "$a" | grep -c "^$(printf '\001')") marca de truncado)"
p3=$(q "sudo apt install python3-pi"); echo "$p3" | grep -qx python3-pip || fail "python3-pi -> $p3"; echo "python3-pi: $(echo "$p3" | tr '\n' ' ')"
z=$(q "apt install zzzz"); [ -z "$z" ] || fail "zzzz -> $z"; echo "zzzz: ninguno"
g=$(q "git che"); echo "$g" | grep -qx checkout || fail "git che -> $g"; echo "git che: $(echo "$g" | tr '\n' ' ')"
s=$(q "apt show python3-pi"); echo "$s" | grep -qx python3-pip || fail "apt show -> $s"
i=$(q "sudo apt remove git"); echo "$i" | grep -qx git || fail "remove -> $i"
c=$(q "sudo git che"); echo "$c" | grep -qx checkout || fail "sudo git che -> $c"
n=$(q "apt install lib" ); [ "$(echo "$n" | wc -l)" -ge 190 ] && echo "lib: tope respetado ($(echo "$n" | wc -l) filas, marca de truncado incluida)" || fail "lib no se trunca: $(echo "$n" | wc -l)"
run sh -c 'rm -f /tmp/pwned'; q 'apt install $(touch /tmp/pwned)' >/dev/null; q 'apt install `touch /tmp/pwned`' >/dev/null; q 'apt install x;touch /tmp/pwned' >/dev/null
run sh -c 'test ! -e /tmp/pwned' || fail "se ejecutó una línea insegura"
echo "tiempo total $(awk -v a="$t0" -v b="$(date +%s.%N)" 'BEGIN{printf "%.1f", b-a}') s"; echo OK
