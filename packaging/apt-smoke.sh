#!/bin/bash
# SPDX-License-Identifier: GPL-3.0-or-later
set -euo pipefail
cd "$(dirname "$0")/.."
SRC_CACHE="$PWD/native/sources" bash native/tests/build-proot-x86.sh "$PWD/build/native"
cp -L /usr/lib/aarch64-linux-gnu/libtalloc.so.2 build/native/
mkdir -p build/guest-test
python3 - <<'PY'
from pathlib import Path
src=Path('app/src/full/java/org/nivoshell/penguinshell/full/linux/MobilePackages.kt').read_text()
for name in ['terminal', 'apt']:
    script=src.split('val '+name+' = """\n',1)[1].split('""".trimStart()',1)[0].replace('¤',chr(36))
    Path('build/guest-test/'+name).write_text(script)
PY
docker run --rm -v "$PWD/build/guest-test:/fixtures:ro" -v "$PWD/app/src/full/assets/debian.tgz:/image.tgz:ro" -v "$PWD/build/native:/ptest:ro" -i penguin-xfce:local /bin/bash -es <<'CONTAINER'
set -eu
root=/data/user/0/org.nivoshell.penguinshell.xfce.lab/files/linux/distros/debian/rootfs
mkdir -p "$root"
chown 10234:10234 "$root"
(umask 077; setpriv --reuid=10234 --regid=10234 --clear-groups tar --no-same-owner --same-permissions -xzf /image.tgz -C "$root")
cd "$root"
useradd -m -G sudo -s /bin/bash guest
password="$(head -c 18 /dev/urandom | base64)"
printf 'guest:%s\n' "$password" | chpasswd
mkdir -p home/guest
cp /etc/{passwd,group,hosts,resolv.conf,shadow,gshadow} etc/
echo '127.0.0.1 penguin' >>etc/hosts
printf 'Defaults !use_pty\nguest ALL=(ALL:ALL) ALL\n' >etc/sudoers.d/90-tl-user
chmod 440 etc/sudoers.d/90-tl-user
echo 'APT::Sandbox::User "root";' >etc/apt/apt.conf.d/99terminal-launcher
sed -i 's|http://deb.debian.org|https://deb.debian.org|g;s|http://security.debian.org|https://deb.debian.org|g' etc/apt/sources.list.d/debian.sources
chown -R 10234:10234 home/guest etc
chmod 700 tmp
ls -l usr/bin/sudo
sed "s/:1000:1000:/:10234:10234:/" etc/passwd >tmp/passwd
sed "s/:1000:/:10234:/" etc/group >tmp/group
chown 10234:10234 tmp/{passwd,group}
run_guest() {
  setpriv --reuid=10234 --regid=10234 --clear-groups env LD_LIBRARY_PATH=/ptest PROOT_HOSTNAME=penguin PROOT_LOADER=/ptest/loader \
    /ptest/proot --kill-on-exit --link2symlink -i 1000:1000 -r "$root" -b /dev -b /proc -b /sys -w /home/guest \
    /usr/bin/env -i HOME=/home/guest USER=guest LOGNAME=guest PATH=/usr/local/sbin:/usr/local/bin:/usr/sbin:/usr/bin:/sbin:/bin \
    LANG=C.UTF-8 GLIBC_TUNABLES=glibc.pthread.rseq=0 "$@"
}
dbus_env=(NSS_WRAPPER_PASSWD=/tmp/passwd NSS_WRAPPER_GROUP=/tmp/group LD_PRELOAD=/usr/local/lib/ps-session.so:/usr/lib/aarch64-linux-gnu/libnss_wrapper.so:/usr/local/lib/ps-accept.so)
cat /fixtures/terminal >>etc/bash.bashrc
install -m 755 -o 10234 -g 10234 /fixtures/apt usr/local/bin/apt
echo 'The native terminal and graphical shell must both retain authentication'
for path in console xfce; do
  extra=()
  if [ "$path" = xfce ]; then extra=("${dbus_env[@]}"); fi
  run_guest "${extra[@]}" /bin/bash -ic 'test "$(id -u)" = 1000 && ! sudo -kn true'
  printf '%s\n' "$password" | run_guest "${extra[@]}" /bin/bash -ic 'test "$(sudo -kS id -u)" = 0'
done
# Run in a PTY like a terminal, with simulated user input. Do not log input.
export -f run_guest
export root
cat >/tmp/test-guest <<'TEST'
#!/bin/bash
run_guest NSS_WRAPPER_PASSWD=/tmp/passwd NSS_WRAPPER_GROUP=/tmp/group LD_PRELOAD=/usr/local/lib/ps-session.so:/usr/lib/aarch64-linux-gnu/libnss_wrapper.so:/usr/local/lib/ps-accept.so /bin/bash -ic 'sudo -kS apt install hello && hello'
TEST
test -z "$(ls -A var/lib/apt/lists)"
SHELL=/bin/bash script -E never -qefc 'bash /tmp/test-guest' /dev/null <<<"$password"
test -x usr/bin/hello
printf '%s\n' "$password" | run_guest /bin/bash -ic 'sudo -kS apt install -y tree && tree --version'
CONTAINER
