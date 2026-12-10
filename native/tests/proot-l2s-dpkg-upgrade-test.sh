#!/bin/bash
# ruta completa de actualización de dpkg con --link2symlink en forma arm64 (solo syscalls *at).
# Uso: proot-l2s-dpkg-upgrade-test.sh <proot-emu-viejo|-> <proot-emu-nuevo> <loader> <rootfs.tar.gz> (necesita red)
# Los proot «emu» salen de build-proot-x86-arm64emu.sh (8 parches = = ).
# A) con el viejo: libzstd1 1.5.7+dfsg-1 -> +deb13u1 falla como en el móvil; se mueve el rootfs y el nuevo
# lo repara con el guion de arranque y full-upgrade. (se salta si el viejo es «-»)
# B) con el nuevo y un rootfs limpio: full-upgrade, perl git python3, unlink/rename/rmdir/chmod/stat de
# enlaces .l2s, quitar git (purge) y comprobar que no queda ninguna cadena .l2s rota.
set -uo pipefail
OLD=$1; NEW=$(readlink -f "$2"); L=$(readlink -f "$3"); TAR=$(readlink -f "$4")
T=$(mktemp -d /tmp/l2s-upg.XXXXXX); trap 'rm -rf "$T"' EXIT
run() { local pb=$1 r=$2 ns=PROOT_NO_SECCOMP=1; [ -n "${TL_SECCOMP:-}" ] && ns=TL_SECCOMP=1; shift 2; env PROOT_LOADER="$L" "$ns" timeout 1800 "$pb" --kill-on-exit --link2symlink -0 -r "$r" -b /dev -b /proc -b /sys -w /root /usr/bin/env -i PATH=/usr/sbin:/usr/bin:/sbin:/bin HOME=/root TERM=dumb "$@"; }
# El guion de arranque , igual letra a letra.
STARTUP='DEBIAN_FRONTEND=noninteractive dpkg --configure -a; DEBIAN_FRONTEND=noninteractive apt-get update -q && dpkg-query -W -f '"'"'${db:Status-Abbrev} ${binary:Package}\n'"'"' | awk '"'"'substr($1,3,1)=="R"{print $2}'"'"' | DEBIAN_FRONTEND=noninteractive xargs -r apt-get -y -q install --reinstall && DEBIAN_FRONTEND=noninteractive apt-get -y -q --fix-broken install && DEBIAN_FRONTEND=noninteractive apt-get install -y -q --no-install-recommends bash-completion procps libterm-readline-gnu-perl'
broken() { # cadenas .l2s rotas: nombres o intermedios que apuntan a un .l2s.* que no existe
  find "$1" -xdev -type l -printf '%p\t%l\n' 2>/dev/null | awk -F'\t' '{n=$2; sub(/.*\//,"",n); if (n ~ /^\.l2s\./) print $1}' |
    while read -r p; do [ -e "$p" ] || echo "$p"; done; }
fail() { echo "FAIL: $*"; exit 1; }
if [ "$OLD" != - ]; then
  OLD=$(readlink -f "$OLD"); mkdir -p "$T/a/rootfs"; tar xzf "$TAR" -C "$T/a/rootfs"
  run "$OLD" "$T/a/rootfs" sh -c 'apt-get update -q >/dev/null && DEBIAN_FRONTEND=noninteractive apt-get install -y -q libzstd1' > "$T/a.log" 2>&1 && fail "el viejo no reproduce el fallo"
  grep -m1 "unable to securely remove" "$T/a.log" || { tail -5 "$T/a.log"; fail "otro error con el viejo"; }
  echo "tras el fallo: $(run "$OLD" "$T/a/rootfs" sh -c 'dpkg -l libzstd1 | tail -1 | cut -c1-60; apt-get check >/dev/null 2>&1 && echo apt-check-ok || echo apt-check-falla' 2>&1 | tr '\n' ' ')"
  mkdir -p "$T/b/distros/debian"; mv "$T/a/rootfs" "$T/b/distros/debian/rootfs"; R="$T/b/distros/debian/rootfs"
  run "$NEW" "$R" /bin/sh -c "$STARTUP" > "$T/a2.log" 2>&1 || { tail -8 "$T/a2.log"; fail "el arranque no repara"; }
  run "$NEW" "$R" sh -c 'DEBIAN_FRONTEND=noninteractive apt-get -y -q full-upgrade' > "$T/a3.log" 2>&1 || { tail -8 "$T/a3.log"; fail "full-upgrade tras reparar"; }
  out=$(run "$NEW" "$R" sh -c 'dpkg-query -W -f "\${Version}\n" libzstd1; dpkg --audit && echo audit-ok; apt-get check >/dev/null && echo check-ok; ls /usr/lib/x86_64-linux-gnu/ | grep -c "dpkg-tmp\|dpkg-new"')
  echo "$out"; echo "$out" | grep -qx "1.5.7+dfsg-1+deb13u1" && echo "$out" | grep -qx audit-ok && echo "$out" | grep -qx check-ok && echo "$out" | tail -1 | grep -qx 0 || fail "A: estado final"
  b=$(broken "$R"); [ -z "$b" ] || fail "A: cadenas rotas: $b"
  echo "A OK"
fi
mkdir -p "$T/c"; tar xzf "$TAR" -C "$T/c"; R="$T/c"
run "$NEW" "$R" sh -c 'apt-get update -q >/dev/null && DEBIAN_FRONTEND=noninteractive apt-get -y -q full-upgrade && DEBIAN_FRONTEND=noninteractive apt-get install -y -q --no-install-recommends perl git python3' > "$T/c1.log" 2>&1 || { tail -8 "$T/c1.log"; fail "B: full-upgrade + perl git python3"; }
out=$(run "$NEW" "$R" sh -c '
  stat -c %h /usr/bin/perlbug; cmp /usr/bin/perlbug /usr/bin/perlthanks && echo perl-same
  n=$(find /usr/lib/git-core -maxdepth 1 ! -name ".l2s.*" -exec stat -L -c %h {} + | awk "\$1>1" | wc -l); [ "$n" -gt 0 ] && echo git-links-$n
  git --version >/dev/null && echo git-ok; python3 -c "print(\"py-ok\")"; perl -e "print qq(perl-ok\n)"
  cd /tmp && rm -rf e && mkdir e && cd e && echo hi > a && ln a b && mv b c && rmdir c 2>/dev/null; stat -c %h a c | tr "\n" " "; echo
  rm c && cat a && stat -c %h a; ln a d && { mv a d 2>/dev/null; true; } && stat -c %h d; chmod 4755 d && stat -c %a a; rm d && cat a && stat -c %h a && ls | wc -l && rm a && ls -A | wc -l
  DEBIAN_FRONTEND=noninteractive apt-get -y -q purge git >/dev/null && echo purge-ok; ls -A /usr/lib/git-core 2>/dev/null | wc -l
  dpkg --audit && echo audit-ok')
echo "$out"
for w in 2 perl-same git-ok py-ok perl-ok "2 2 " hi 1 4755 purge-ok audit-ok 0; do echo "$out" | grep -qxF -- "$w" || fail "B ($w)"; done
echo "$out" | grep -q '^git-links-' || fail "B (git sin enlaces duros)"
b=$(broken "$R"); [ -z "$b" ] || fail "B: cadenas rotas: $b"
left=$(find "$R/usr/lib/git-core" -name '.l2s.*' 2>/dev/null | wc -l); [ "$left" = 0 ] || fail "B: quedan $left .l2s en git-core"
echo "B OK"; echo OK
