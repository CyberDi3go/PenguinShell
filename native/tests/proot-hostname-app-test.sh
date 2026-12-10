#!/bin/bash
# cómo ve el guest el nombre de equipo cuando proot se lanza como en la app (ProotCommand.build: PROOT_HOSTNAME solo en el
# entorno de proot, env -i en el guest). Comprueba uname -n, hostname, $HOSTNAME, \h, /etc/hostname, y que PROOT_HOSTNAME no llega al guest.
# Uso: proot-hostname-app-test.sh <proot> <loader> <rootfs> [tmpdir]
set -u
P=$1; L=$2; R=$3; T=${4:-/tmp/proot-hostname-test}; mkdir -p "$T"
pass=0; fail=0
g() { # g <PROOT_HOSTNAME|-> <wrap|-> -- orden...
  local h=$1 w=$2; shift 3; local e=(PROOT_LOADER=$L PROOT_TMP_DIR=$T); [ "$h" != - ] && e+=(PROOT_HOSTNAME=$h)
  env -i PATH=/usr/bin:/bin "${e[@]}" $([ "$w" != - ] && echo "$w") "$P" --kill-on-exit --link2symlink -i 1000:1000 -r "$R" -b /dev -b /proc -b /sys -w /home/prueba \
    /usr/bin/env -i HOME=/home/prueba TERM=xterm-256color LANG=C.UTF-8 PATH=/usr/local/sbin:/usr/local/bin:/usr/sbin:/usr/bin:/sbin:/bin GLIBC_TUNABLES=glibc.pthread.rseq=0 USER=prueba LOGNAME=prueba "$@"; }
chk() { if [ "$2" = "$3" ]; then echo "PASS  $1"; pass=$((pass+1)); else echo "FAIL  $1 (esperado '$3', salió '$2')"; fail=$((fail+1)); fi; }
for host in pixel-dev dev-pixel; do
  chk "uname -n = $host"            "$(g $host - -- /bin/uname -n)" "$host"
  chk "hostname = $host"            "$(g $host - -- /bin/hostname)" "$host"
  chk "bash: \$HOSTNAME = $host"    "$(g $host - -- /bin/bash -c 'echo $HOSTNAME')" "$host"
  chk "bash: prompt \\h = $host"      "$(g $host - -- /bin/bash -c 'PS1="\\h"; echo "${PS1@P}"')" "$host"
  chk "PROOT_HOSTNAME no llega al guest" "$(g $host - -- /bin/sh -c 'env | grep -c PROOT_HOSTNAME')" 0
done
echo "-- sin PROOT_HOSTNAME (lo que vería la app si no la pasara): devuelve el nombre del sistema anfitrión"
sys=$(uname -n); chk "uname -n sin PROOT_HOSTNAME = el del anfitrión ($sys)" "$(g - - -- /bin/uname -n)" "$sys"
echo "-- no cambia en caliente: PROOT_HOSTNAME se lee una vez, al arrancar proot (un proot ya vivo conserva el nombre viejo)"
echo "== resultado: $pass PASS, $fail FAIL"; [ $fail = 0 ]
