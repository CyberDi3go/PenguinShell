#!/bin/bash
# SPDX-License-Identifier: GPL-3.0-or-later
set -euo pipefail
cd "$(dirname "$0")/.."
P=app/src/main/java/org/nivoshell/penguinshell/ui/desktop
javac -d build/smoke "$P/DesktopWire.java" "$P/DesktopInput.java" packaging/Smoke.java
test -r /usr/lib/aarch64-linux-gnu/libtalloc.so.2
SRC_CACHE="$PWD/native/sources" bash native/tests/build-proot-x86.sh "$PWD/build/native"
cp -L /usr/lib/aarch64-linux-gnu/libtalloc.so.2 build/native/
mkdir -p build/guest-test
if [[ ! -s app/src/full/assets/packages-arm64.txt ]]; then bash packaging/catalog.sh; fi
cp app/src/full/assets/packages-arm64.txt build/guest-test/
python3 - <<'PY'
from pathlib import Path
src=Path('app/src/full/java/org/nivoshell/penguinshell/full/linux/MobilePackages.kt').read_text()
for name in ['terminal', 'apt']:
    script=src.split('val '+name+' = """\n',1)[1].split('""".trimStart()',1)[0].replace('¤',chr(36))
    Path('build/guest-test/'+name).write_text(script)
PY
mkdir -p build/frames
docker run --rm --network none -v "$PWD/app/src/full/assets/debian.tgz:/image.tgz:ro" -v "$JAVA_HOME:/jdk:ro" -v "$PWD/build/guest-test:/mobile-init:ro" -v "$PWD/build/smoke:/javatest:ro" \
  -v "$PWD/app/src/full/assets/desk:/data-input:ro" -v "$PWD/build/native:/ptest:ro" \
  -v "$PWD/build/frames:/frames" -i penguin-xfce:local /bin/bash -es <<'CONTAINER'
set -eu
useradd -m -u 1000 -s /bin/bash guest
bridge=/data/user/0/org.nivoshell.penguinshell.xfce.lab/files/desk
root="${bridge%/desk}/linux/distros/debian/rootfs"
mkdir -p "$bridge" "$root"
chown 10234:10234 "$root"
# Same path depth and per-app ownership model as the Android installation.
(umask 077; setpriv --reuid=10234 --regid=10234 --clear-groups tar --no-same-owner --no-same-permissions -xzf /image.tgz -C "$root")
mkdir -p "$root/home/guest"
cp /etc/{passwd,group,hosts,resolv.conf} "$root/etc/"
cat /mobile-init/terminal >> "$root/etc/bash.bashrc"
dbus-uuidgen --ensure="$root/etc/machine-id"
chown -R 10234:10234 "$root/home/guest" "$root/etc/"{passwd,group,hosts,resolv.conf,machine-id}
chmod 700 "$root/tmp"
cp /data-input/* /mobile-init/packages-arm64.txt "$bridge"/
# Exercise the exact RC2 menu preference on the first startup.
conf="$root/home/guest/.config/xfce4/xfconf/xfce-perchannel-xml"
mkdir -p "$conf"
sed 's|/usr/share/pixmaps/debian-logo.png|start-here|' /data-input/panel.xml > "$conf/xfce4-panel.xml"
chown -R 10234:10234 "$root/home/guest/.config"
chmod 700 "$bridge"
mkdir -m 700 "$bridge/shm"
echo 'Linux version 6.1.0 (Debian) #1 SMP' > "$bridge/version"
mkfifo "$bridge/in"
exec 8<>"$bridge/in"
chown -R 10234:10234 /home/guest "$bridge" /frames
cd /frames
for n in 1 2; do
  rm -f "$bridge"/{stage-*,complete,failed}
  setpriv --reuid=10234 --regid=10234 --clear-groups env LD_LIBRARY_PATH=/ptest PROOT_LOADER=/ptest/loader \
    /ptest/proot --kill-on-exit --link2symlink -i 1000:1000 -r "$root" -b /dev -b /proc -b /sys -b "$bridge:/mnt/desk" -b "$bridge/shm:/dev/shm" -b "$bridge/version:/proc/version" -w /home/guest \
    /usr/bin/env -i HOME=/home/guest USER=guest LOGNAME=guest PATH=/usr/local/sbin:/usr/local/bin:/usr/sbin:/usr/bin:/sbin:/bin \
    LANG=C.UTF-8 GLIBC_TUNABLES=glibc.pthread.rseq=0 /bin/sh -c 'exec /bin/bash /mnt/desk/start-xfce' <&8 &
  pid=$!
  for i in {1..300}; do
    [[ -f "$bridge/ready" ]] && break
    kill -0 "$pid" || break
    sleep .2
  done
  ls -la "$bridge"
  test -f "$bridge/ready"
  grep -Fx painted "$bridge"/r.*/panel
  echo "Session $n published the initial Xfce background"
  test "$(stat -c %a "$bridge/display.sock")" = 600
  test -S "$root/tmp/.X11-unix/X27"
  if grep -F '@/tmp/.X11-unix/X27' /proc/net/unix; then exit 1; fi
  test "$(wc -l </proc/net/tcp)" -eq 1
  if [[ -r /proc/net/tcp6 ]]; then test "$(wc -l </proc/net/tcp6)" -eq 1; fi
  if ! setpriv --reuid=10234 --regid=10234 --clear-groups timeout 110 /jdk/bin/java -Djava.awt.headless=true -cp /javatest org.nivoshell.penguinshell.ui.desktop.Smoke "$bridge"; then
    grep -E 'property name="(length|position|inset)"' "$conf/xfce4-panel.xml" || :
    exit 1
  fi
  pgrep -u 10234 -x thunar || pgrep -u 10234 -x Thunar
  pgrep -u 10234 -x mousepad
  pgrep -u 10234 -x xfce4-terminal
  test "$(cat "$root/home/guest/xfce-probe")" = 1000
  grep -Fx 'sudo apt install libreoffice-writer' "$root/home/guest/xfce-completion"
  echo "Xfce Terminal keyboard Tab completed the package"
  rm "$root/home/guest/xfce-probe" "$root/home/guest/xfce-completion"
  echo "Files, editor and terminal running. Terminal UID verified."
  if [[ $n == 1 ]]; then
    old=$(pgrep -u 10234 -x xfce4-panel | head -1)
    editor=$(pgrep -u 10234 -x mousepad | head -1)
    kill -KILL "$old"
    for i in {1..70}; do
      current=$(pgrep -u 10234 -x xfce4-panel | grep -vx "$old" | head -1 || :)
      [[ -n $current ]] && break
      sleep .2
    done
    test -n "$current"
    sleep 1
    kill -0 "$current" "$editor" "$pid"
    test -f "$bridge/ready"
    echo "Panel recovered and the original editor is still running"
  fi
  echo quit >&8
  code=0; wait "$pid" || code=$?
  sleep 1
  echo "PRoot status $code"
  ls -la "$bridge"
  test "$code" -eq 0 || test "$code" -eq 143
  if pgrep -u 10234 -x "Xtigervnc|xfwm4|xfce4-panel|xfdesktop|mousepad|dbus-daemon|thunar|Thunar|xfce4-terminal"; then exit 1; fi
  test ! -S "$bridge/bus"
  test ! -e "$bridge/failed"
  test -f "$bridge/complete"
  test ! -f "$bridge/viewer-key"
  test ! -S "$bridge/display.sock"
  grep -F 'debian-logo.png' "$conf/xfce4-panel.xml"
  echo "Session $n stopped cleanly"
done
CONTAINER
test -s build/frames/test-editor.png
