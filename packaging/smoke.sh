#!/bin/bash
# SPDX-License-Identifier: GPL-3.0-or-later
set -euo pipefail
cd "$(dirname "$0")/.."
P=app/src/main/java/org/nivoshell/penguinshell/ui/desktop
javac -d build/smoke "$P/DesktopWire.java" "$P/DesktopInput.java" packaging/Smoke.java
d=$(mktemp -d)
trap 'docker rm -f ps-smoke >/dev/null 2>&1 || true; rm -rf "$d"' EXIT
cp app/src/full/assets/desk/* "$d/"
mkfifo "$d/in"
exec 8<>"$d/in"
docker run -d -e PATH=/usr/local/sbin:/usr/local/bin:/usr/sbin:/usr/bin:/sbin:/bin --network none --name ps-smoke -v "$d:/mnt/desk" -e PS_UID="$(id -u)" penguin-xfce:local \
    bash -ec 'useradd -m -u "$PS_UID" -s /bin/bash guest
      dbus-uuidgen --ensure=/etc/machine-id
      exec setpriv --reuid=guest --regid=guest --init-groups env -i USER=guest LOGNAME=guest HOME=/home/guest PATH=/usr/local/bin:/usr/bin:/bin \
        /bin/bash /mnt/desk/start-xfce </mnt/desk/in' >/dev/null
for i in {1..120}; do
  [[ -f "$d/ready" ]] && break
  [[ "$(docker inspect -f '{{.State.Running}}' ps-smoke)" == true ]] || break
  sleep .5
done
docker logs ps-smoke | tail -40
ls -la "$d" | cut -c1-120
test -f "$d/ready"
test "$(stat -c %a "$d/display.sock")" = 600
docker exec ps-smoke bash -ec 'test $(wc -l </proc/net/tcp) -eq 1; if test -r /proc/net/tcp6; then test $(wc -l </proc/net/tcp6) -eq 1; fi'
timeout 35 java -Djava.awt.headless=true -cp build/smoke org.nivoshell.penguinshell.ui.desktop.Smoke "$d"
echo quit >&8
timeout 15 docker wait ps-smoke
docker logs ps-smoke 2>&1 | tail -10
test -f "$d/complete"
test ! -f "$d/viewer-key" && test ! -S "$d/display.sock"
echo 'Session stopped cleanly'
