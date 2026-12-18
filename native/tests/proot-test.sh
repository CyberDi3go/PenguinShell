#!/bin/bash
# Pruebas del proot parcheado (link2symlink, fake setuid bajo SIGSYS, hostname, auditoría) en un PC x86_64.
# Uso: proot-test.sh <proot> <loader> <rootfs.tar.gz> [carpeta-de-trabajo]
#   NO_NET=1       salta lo que usa la red (apt)
#   OLD_PROOT=<bin> OLD_LOADER=<loader>  además daña un rootfs con el proot viejo y prueba la reparación
# El rootfs se extrae en <carpeta>/rootfs (ruta absoluta fija: los enlaces falsos de proot la llevan dentro).
# La prueba bajo SIGSYS usa tl-seccomp-exec.c (filtro que imita al de zygote: setuid... -> SIGSYS).
set -u
HERE="$(cd "$(dirname "$0")" && pwd)"
P=$(readlink -f "$1"); L=$(readlink -f "$2"); TAR=$(readlink -f "$3"); W=$(readlink -f "${4:-/tmp/proot-test}")
mkdir -p "$W/tmp"; gcc -O2 -Wall -o "$W/tl-seccomp-exec" "$HERE/tl-seccomp-exec.c" || exit 2
WRAP="$W/tl-seccomp-exec"; R="$W/rootfs"; pass=0; fail=0
ok()  { echo "PASS  $1"; pass=$((pass+1)); }
bad() { echo "FAIL  $1"; fail=$((fail+1)); }
check() { if [ "$2" = "$3" ]; then ok "$1"; else bad "$1 (esperado '$3', salió '$2')"; fi; }
# gp <ids> <home> -- orden...   (proot de la app: env -i, sin variables de proot en el guest)
gp() { local ids=$1 home=$2; shift 3
  PROOT_LOADER=$L PROOT_TMP_DIR=$W/tmp ${GWRAP:-} "$P" --kill-on-exit --link2symlink $ids -r "$R" -b /dev -b /proc -b /sys -w "$home" \
    /usr/bin/env -i HOME=$home TERM=xterm LANG=C.UTF-8 PATH=/usr/local/sbin:/usr/local/bin:/usr/sbin:/usr/bin:/sbin:/bin "$@"; }
fresh() { rm -rf "$R"; mkdir -p "$R"; tar -xpzf "$TAR" --no-same-owner -C "$R" || exit 2; }

fresh
echo "== 1. enlaces duros (unlink/link/rename no tocan el original)"
out=$(gp -0 /root -- /bin/sh -c '
set -e; mkdir -p /root/t; cd /root/t; echo datos > a
ln a b; rm a; [ "$(cat b)" = datos ] && echo b_ok_tras_borrar_a
ln b c; [ "$(stat -c %h b)" = 2 ] && echo nlink_2
mv c d; [ "$(cat d)" = datos ] && echo mv_enlace_ok
echo nuevo > e; mv e d; [ "$(cat d)" = nuevo ] && [ "$(cat b)" = datos ] && echo rename_sobre_enlace_ok
rm b; [ "$(cat d)" = nuevo ] && echo fin
ln d f; rm f; rm d; [ ! -e d ] && [ ! -e f ] && echo todo_borrado
mkdir x; echo y > x/p; ln x/p x/q; rm -rf x; [ ! -e x ] && echo rm_rf_ok
ls -l /root/t >/dev/null; stat /root/t >/dev/null; echo stat_ok' 2>&1)
for k in b_ok_tras_borrar_a nlink_2 mv_enlace_ok rename_sobre_enlace_ok todo_borrado rm_rf_ok stat_ok; do
  case "$out" in *$k*) ok "enlaces: $k";; *) bad "enlaces: $k"; echo "$out" | tail -3;; esac; done
echo "  $(find "$R/root/t" -name '.l2s.*' | wc -l) restos .l2s en /root/t (esperado 0)"
check "enlaces: sin restos .l2s" "$(find "$R/root/t" -name '.l2s.*' | wc -l)" 0
out=$(gp -0 /root -- /bin/sh -c 'ls -l /var/lib/dpkg/status >/dev/null; cd /root/t; echo a>a; ln a b; stat b | head -2 | tail -1' 2>&1)
case "$out" in *regular*) ok "stat/statx de un enlace falso sin basura";; *) bad "statx de un enlace falso: $out";; esac
out=$(for i in $(seq 1 200); do gp -0 /root -- /bin/sh -c 'env | grep -c PROOT' 2>&1; done | sort | uniq -c)
check "fstat de tuberías sin EPERM al azar (200 pruebas)" "$(echo $out)" "200 0"

echo "== 2. dpkg"
out=$(gp -0 /root -- /bin/sh -c 'echo "base-files hold" | dpkg --set-selections; echo rc=$?; echo "base-files install" | dpkg --set-selections; dpkg --audit; echo audit=$?; wc -c < /var/lib/dpkg/status; wc -c < /var/lib/dpkg/status-old; ls /var/lib/dpkg | grep -c l2s' 2>&1)
case "$out" in *rc=0*audit=0*) ok "dpkg --set-selections y --audit";; *) bad "dpkg: $out";; esac
st=$(echo "$out" | tail -3 | head -1); so=$(echo "$out" | tail -2 | head -1)
[ "${st:-0}" -gt 10000 ] && [ "${so:-0}" -gt 10000 ] && ok "status y status-old intactos ($st y $so bytes)" || bad "status/status-old ($st, $so)"

echo "== 3. useradd / userdel"
out=$(gp -0 /root -- /bin/sh -c 'useradd -m -s /bin/bash tuser; echo u1=$?; useradd -m tuser2; echo u2=$?; userdel -rf tuser 2>&1; userdel -rf tuser2 2>&1; echo d=$?' 2>&1)
case "$out" in *u1=0*u2=0*) ok "useradd";; *) bad "useradd: $out";; esac
left=$(ls -A "$R/etc" | grep -E '\.lock$|\.l2s\.|\.[0-9]{6}$' | grep -v '^\.pwd\.lock$' | tr '\n' ' ')
check "useradd: sin .lock ni .l2s huérfanos en /etc" "$left" ""

echo "== 4. hostname (PROOT_HOSTNAME) y variable no heredada"
out=$(PROOT_HOSTNAME=pixel-dev gp -0 /root -- /bin/sh -c 'uname -n; hostname; env | grep -c PROOT' 2>&1 | tr '\n' ' ')
check "uname -n y hostname" "$out" "pixel-dev pixel-dev 0 "
out=$(PROOT_HOSTNAME='Bad_Name!' gp -0 /root -- /bin/sh -c 'uname -n' 2>&1); [ "$out" != 'Bad_Name!' ] && ok "nombre inválido ignorado ($out)" || bad "nombre inválido"
out=$(PROOT_HOSTNAME='-malo' gp -0 /root -- /bin/sh -c 'uname -n' 2>&1); [ "$out" != '-malo' ] && ok "guion inicial ignorado" || bad "guion inicial"
out=$(PROOT_HOSTNAME=$(printf 'a%.0s' $(seq 1 64)) gp -0 /root -- /bin/sh -c 'uname -n | wc -c' 2>&1); [ "$out" != 65 ] && ok "64 caracteres ignorado" || bad "64 caracteres"

if [ -z "${NO_NET:-}" ]; then
echo "== 5. apt install sudo bash-completion procps (proot -0, como la pasada de alta)"
out=$(gp -0 /root -- /bin/sh -c 'export DEBIAN_FRONTEND=noninteractive; apt-get update -q >/dev/null 2>&1; apt-get install -y -q --no-install-recommends sudo ca-certificates bash-completion procps 2>&1 | tail -3; echo apt=$?; dpkg --audit; echo audit=$?; dpkg -l sudo procps bash-completion | grep -c ^ii' 2>&1)
case "$out" in *audit=0*3) ok "apt install sudo bash-completion procps + dpkg --audit";; *) bad "apt install: $out";; esac
fi

echo "== 6. usuario, sudo -i, su -> sudo -i  (-i 1000:1000, con y sin SIGSYS)"
gp -0 /root -- /bin/sh -c 'useradd -m -u 1000 -U -s /bin/bash -G sudo prueba 2>/dev/null; echo "prueba:Clave-prueba-123" | chpasswd; passwd -l root >/dev/null; printf "prueba ALL=(ALL:ALL) ALL\n" > /etc/sudoers.d/90-tl-user; chmod 440 /etc/sudoers.d/90-tl-user; echo "debconf debconf/frontend select Teletype" | debconf-set-selections' >/dev/null 2>&1
mkdir -p "$R/usr/local/bin"; cat > "$R/usr/local/bin/su" <<'SU'
#!/bin/sh
case "$#:${1-}" in 0:|1:-|1:-l|1:--login) exec sudo -i ;; *) exec /usr/bin/su "$@" ;; esac
SU
chmod 755 "$R/usr/local/bin/su"
if [ -x "$R/usr/bin/sudo" ]; then
for mode in plain trap; do
  w=-; [ $mode = trap ] && w=$WRAP
  PROOT_TMP_DIR=$W/tmp PROOT_HOSTNAME=pixel-dev python3 "$HERE/proot-pty.py" $w "$P" "$L" "$R" "-i 1000:1000" /home/prueba prueba -- \
   '\$ =>id -un; sudo -i' 'assword.*: =>Clave-prueba-123' '# =>id -u; id -un; hostname; exit' \
   '\$ =>id -un; sudo -k; su -' 'assword.*: =>Clave-prueba-123' '# =>id -u; exit' \
   '\$ =>sudo -k; su' 'assword.*: =>mala1' 'assword.*: =>mala2' 'assword.*: =>mala3' 'attempts=>echo FIN-$(id -u)' 'FIN-1000=>exit' > "$W/pty-$mode.txt" 2>&1
  t=$(tr -d '\r' < "$W/pty-$mode.txt")
  case "$t" in *"prueba"*"
0
root
pixel-dev
"*) ok "[$mode] sudo -i da root (uid 0, hostname pixel-dev) y exit vuelve";; *) bad "[$mode] sudo -i"; echo "$t" | tail -12;; esac
  [ "$(echo "$t" | grep -c '^0$')" -ge 2 ] && ok "[$mode] su - redirige a sudo -i (uid 0)" || bad "[$mode] su -"
  case "$t" in *"3 incorrect password attempts"*"FIN-1000"*) ok "[$mode] contraseña mala: sin root y sigue como usuario";; *) bad "[$mode] contraseña mala";; esac
  case "$t" in *"audit message"*) bad "[$mode] aviso de audit";; *) ok "[$mode] sin aviso 'unable to send audit message'";; esac
done
else echo "(sin sudo en el rootfs: salta la sección 6; no uses NO_NET=1 con ella)"; fi

echo "== 7. sin fake_id0, SIGSYS: 0 si no cambia el id, -EPERM si pide otro"
gcc -O2 -Wall -o "$R/tmp/sigsys-id-nop" "$HERE/sigsys-id-nop.c" || exit 2
# Sin -0/-i, con el filtro que imita a zygote.
out=$(PROOT_LOADER=$L PROOT_TMP_DIR=$W/tmp "$WRAP" "$P" --kill-on-exit --link2symlink -r "$R" -b /dev -b /proc -b /sys -w /tmp \
  /usr/bin/env -i HOME=/tmp PATH=/usr/sbin:/usr/bin:/sbin:/bin /tmp/sigsys-id-nop 2>&1)
echo "$out" | sed -n "s/^/  /p"
# errno 1 = EPERM.  Un uid 0 de verdad (root del PC) no sirve para esta prueba.
if [ "$(id -u)" = 0 ]; then echo "AVISO: se corre como root del host; setuid(0) no distingue EPERM"; fi
case "$out" in
  *nop_setuid=0\ errno=0*nop_setresuid=0\ errno=0*nop_setgid=0\ errno=0*) ok "sin fake_id0: setuid(getuid()) / setresuid(-1,-1,-1) / setgid = 0";;
  *) bad "sin fake_id0, llamada que no cambia: $out";;
esac
case "$out" in
  *setuid0=-1\ errno=1*setresuid0=-1\ errno=1*setgid0=-1\ errno=1*) ok "sin fake_id0: setuid(0) / setresuid(0,0,0) / setgid(0) = -EPERM";;
  *) bad "sin fake_id0, cambio de id: $out";;
esac

echo "== resultado: $pass PASS, $fail FAIL"
[ $fail = 0 ]
