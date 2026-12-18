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
mkdir -p build/frames
bash packaging/catalog.sh
cp app/src/full/assets/packages-arm64.txt build/guest-test/
docker run --rm -v "$PWD/app/src/full/assets/desk:/data-input:ro" -v "$PWD/build/frames:/frames" -v "$PWD/build/guest-test:/fixtures:ro" -v "$PWD/app/src/full/assets/debian.tgz:/image.tgz:ro" -v "$PWD/build/native:/ptest:ro" -i penguin-xfce:local /bin/bash -es <<'CONTAINER'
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
    /ptest/proot --kill-on-exit --link2symlink -i 1000:1000 -r "$root" -b /dev -b /proc -b /sys -b "$bridge:/mnt/desk" -b "$bridge/shm:/dev/shm" -b "$bridge/version:/proc/version" -w /home/guest \
    /usr/bin/env -i HOME=/home/guest USER=guest LOGNAME=guest PATH=/usr/local/sbin:/usr/local/bin:/usr/sbin:/usr/bin:/sbin:/bin \
    LANG=C.UTF-8 GLIBC_TUNABLES=glibc.pthread.rseq=0 "$@"
}
dbus_env=(NSS_WRAPPER_PASSWD=/tmp/passwd NSS_WRAPPER_GROUP=/tmp/group LD_PRELOAD=/usr/local/lib/ps-session.so:/usr/lib/aarch64-linux-gnu/libnss_wrapper.so:/usr/local/lib/ps-accept.so)
cat /fixtures/terminal >>etc/bash.bashrc
install -m 755 -o 10234 -g 10234 /fixtures/apt usr/local/bin/apt
bridge="${root%/linux/*}/desk"
mkdir -p "$bridge"
cp /data-input/* /fixtures/packages-arm64.txt "$bridge"/
chmod 700 "$bridge"
mkdir -m 700 "$bridge/shm"
echo 'Linux version 6.1.0 (Debian) #1 SMP' > "$bridge/version"
dbus-uuidgen --ensure="$root/etc/machine-id"
mkfifo "$bridge/in"; exec 8<>"$bridge/in"
chown -R 10234:10234 "$bridge" "$root/etc/machine-id"
check_tab() {
  run_guest "${dbus_env[@]}" /bin/bash -ic '
    complete -p sudo apt apt-get
    for cmd in "sudo apt install" "apt install" "sudo apt-get install"; do
        COMP_WORDS=($cmd libreoffice-wri)
        COMP_CWORD=$(("${#COMP_WORDS[@]}" - 1))
        for repeat in 1 2 3; do
            __ps_packages || exit 1
            printf "%s\n" "${COMPREPLY[@]}" | grep -Fx libreoffice-writer || exit 1
        done
    done'
}
check_tab
printf '%s\n' "$password" | run_guest /bin/bash -ic 'sudo -kS apt-get -o Acquire::Languages=none -o APT::Update::Error-Mode=any update'
printf '%s\n' "$password" | run_guest /bin/bash -ic 'sudo -kS DEBIAN_FRONTEND=noninteractive apt-get install -y --no-install-recommends libreoffice-writer libreoffice-calc libreoffice-impress libreoffice-draw libreoffice-gtk3 fonts-liberation featherpad qt6-qpa-plugins' > /tmp/apt-log || { tail -30 /tmp/apt-log; exit 1; }
unset password
run_guest /bin/bash -ec 'grep -F "(Debian)" /proc/version; test -r /proc/self/status; touch /dev/shm/check'
test -f "$bridge/shm/check"
ls -l usr/bin/lo{writer,calc,impress,draw}
grep -ahEo '/proc/[a-z_/-]{3,30}' usr/lib/libreoffice/program/{soffice.bin,oosplash,libuno_sal.so.3,libmergedlo.so} | sort -u | head -40 || :

run_guest /bin/bash /mnt/desk/start-xfce <&8 >/tmp/session-log 2>&1 &
desk=$!
for i in {1..300}; do
  [[ -f "$bridge/ready" ]] && break
  kill -0 "$desk" || break
  sleep .3
done
if [[ ! -f "$bridge/ready" ]]; then tail -30 /tmp/session-log; exit 1; fi
rt=$(find "$bridge" -maxdepth 1 -name 'r.??????' -printf '%f')
gui=(DISPLAY=:27 LANG=es_ES.UTF-8 XDG_RUNTIME_DIR=/mnt/desk/$rt XAUTHORITY=/mnt/desk/$rt/Xauthority DBUS_SESSION_BUS_ADDRESS=unix:path=/mnt/desk/bus XDG_SESSION_TYPE=x11 XDG_CURRENT_DESKTOP=XFCE NO_AT_BRIDGE=1 GIO_USE_VFS=local GDK_BACKEND=x11 LIBGL_ALWAYS_SOFTWARE=1)
check_tab
ls usr/lib/libreoffice/program/lib{sc,sw}lo.so || :
ls usr/share/applications/*libre* || :
echo wall-tide >&8
sleep 1
run_guest "${gui[@]}" "${dbus_env[@]}" xfconf-query -c xfce4-panel -p /plugins/plugin-1/button-icon | grep debian-logo
run_guest "${gui[@]}" "${dbus_env[@]}" xfconf-query -c xfce4-desktop -lv | grep tide.svg
# Same environment as Bash after dropping the UI-only preloads.
gui+=("PATH=/usr/local/sbin:/usr/local/bin:/mnt/desk/$rt/bin:/usr/sbin:/usr/bin:/sbin:/bin")
printf "PenguinShell\n" >home/guest/check.txt
run_guest "${gui[@]}" /bin/bash -ec 'command -v libreoffice; libreoffice --headless --convert-to odt check.txt; test -s check.odt; libreoffice --headless --convert-to pdf check.odt; test -s check.pdf'
grep -aq '%PDF' home/guest/check.pdf
echo "ODT and PDF verified"
# Verify a real ODT via a desktop association, including a space in its name.
cp home/guest/check.odt 'home/guest/check file.odt'
chown 10234:10234 'home/guest/check file.odt'
# Do not terminate an opened document to switch modules. That would trigger
# LibreOffice recovery in the next test. Keep the suite running like on a phone.
# Impress opens a modal template chooser on first launch, so open it last.
for mode in terminal calc calc-safe draw associated impress; do
  echo "BEGIN mode=$mode"
  if [[ $mode == terminal ]]; then
      run_guest "${gui[@]}" /bin/bash -c 'exec libreoffice' > /tmp/office-console 2>&1 &
      part=writer
  elif [[ $mode == associated ]]; then
      run_guest "${gui[@]}" "${dbus_env[@]}" /bin/bash -ec 'gio open "/home/guest/check file.odt"; sleep 45' > /tmp/associated 2>&1 &
      part=writer
  else
      echo "$mode" >&8
      part=${mode%-safe}
  fi
  visible=false
  for i in {1..35}; do
    sleep 1
    run_guest "${gui[@]}" xwininfo -root -tree > /tmp/x
    if [[ $mode == associated ]]; then
        if grep -i 'check file.odt.*LibreOffice Writer' /tmp/x; then visible=true; break; fi
    elif grep -Ei "LibreOffice $part" /tmp/x; then visible=true; break; fi
  done
  if [[ $visible != true ]]; then cat /tmp/office-console /tmp/associated || :; tail -30 /tmp/session-log; grep -Ei 'LibreOffice|soffice|recover|recuper|FeatherPad|galculator|zathura|taskmanager|ristretto' /tmp/x || :; exit 1; fi
  win=$(awk -v part="$part" 'index(tolower($0),"libreoffice "part) {print $1;exit}' /tmp/x)
  if [[ $mode == associated ]]; then
      win=$(awk '/check file.odt.*LibreOffice Writer/ {print $1;exit}' /tmp/x)
  fi
  for size in 1280x720 768x1152; do
    run_guest "${gui[@]}" xrandr -s "$size" || run_guest "${gui[@]}" xrandr -q
    sleep .6
    run_guest "${gui[@]}" xwininfo -id "$win" >/tmp/window
    grep 'Map State: IsViewable' /tmp/window
    grep -E 'Absolute|Width:|Height:' /tmp/window
    awk -v res="$size" 'BEGIN{split(res,dim,"x")} /Absolute upper-left X:/{x=$NF} /Absolute upper-left Y:/{y=$NF} /Width:/{w=$NF} /Height:/{h=$NF} END{exit !(x<dim[1] && y<dim[2] && x+w>0 && y+h>0 && w>100 && h>100)}' /tmp/window
  done
  echo "VISIBLE $mode"
  if [[ $mode == calc ]]; then
      # The recovery profile is separate. Require a second Calc window.
      calc_id=$win
  fi
  if [[ $mode == calc-safe ]]; then
      for i in {1..25}; do
          run_guest "${gui[@]}" xwininfo -root -tree > /tmp/x
          if awk -v first="$calc_id" '/LibreOffice Calc/ && $1!=first {print;found=1} END{exit !found}' /tmp/x; then break; fi
          sleep .5
      done
      awk -v first="$calc_id" '/LibreOffice Calc/ && $1!=first {found=1} END{exit !found}' /tmp/x
  fi
  sleep 1
done
# Check a Qt application and the desktop's installed GTK utilities.
run_guest "${gui[@]}" "${dbus_env[@]}" QT_QPA_PLATFORM=xcb QT_QUICK_BACKEND=software featherpad >/tmp/qt-log 2>&1 &
for tool in calculator images tasks; do echo "$tool" >&8; done
run_guest "${gui[@]}" "${dbus_env[@]}" zathura /home/guest/check.pdf >/tmp/pdf-log 2>&1 &
for tool in featherpad galculator ristretto xfce4-taskmanager zathura; do
    for i in {1..25}; do
        run_guest "${gui[@]}" xwininfo -root -tree > /tmp/x
        if grep -i "$tool" /tmp/x | grep -Eq '[0-9]{3,}x[0-9]{2,}'; then break; fi
        sleep 1
    done
    grep -i "$tool" /tmp/x | grep -E '[0-9]{3,}x[0-9]{2,}' || { cat /tmp/qt-log /tmp/pdf-log; grep -E "\x22.*\x22" /tmp/x | tail -50; exit 1; }
    echo "FOUND $tool"
done
if grep -Fi '/proc not mounted' /tmp/office-console /tmp/session-log; then exit 1; fi
echo quit >&8
wait "$desk"
CONTAINER
