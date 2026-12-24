#!/bin/bash
# SPDX-License-Identifier: GPL-3.0-or-later
# Exercise the packaged scripts without a display, root, network, or Docker.
set -euo pipefail
cd "$(dirname "$0")/.."
export DESK=$PWD/app/src/full/assets/desk
for script in "$DESK"/*-xfce; do
    bash -n "$script"
    grep -F "\"${script##*/}\"" app/src/full/java/org/nivoshell/penguinshell/full/linux/FullLinux.kt >/dev/null
done
tmp=$(mktemp -d)
cleanup() {
    if [[ -n ${watcher-} ]]; then
        kill "$watcher" 2>/dev/null || :
        wait "$watcher" 2>/dev/null || :
    fi
    if [[ -n ${session-} ]]; then
        kill "$session" 2>/dev/null || :
        wait "$session" 2>/dev/null || :
    fi
    rm -rf -- "$tmp"
}
trap cleanup EXIT
export HOME="$tmp/home" XDG_RUNTIME_DIR="$tmp/run" TEST="$tmp"
export XDG_CONFIG_HOME="$HOME/.config" XDG_DATA_HOME="$HOME/.local/share"
bin=$tmp/bin
mkdir -p "$bin" "$HOME/Mis documentos" "$HOME/Descargas" "$HOME/Mi escritorio" "$XDG_RUNTIME_DIR"
# Isolated PATH also exercises the stock image without zenity.
for tool in realpath mkdir sleep touch grep cp sed ln cat timeout awk; do ln -s "$(command -v "$tool")" "$bin/"; done
cat >"$bin/fixture" <<'STUB'
#!/bin/bash
set -eu
case "${0##*/}" in
  xdg-user-dir)
    case "$1" in
      DOCUMENTS) echo "$HOME/Mis documentos" ;;
      DESKTOP) echo "$HOME/Mi escritorio" ;;
      DOWNLOAD) echo "$HOME/Descargas" ;;
      *) exit 1 ;;
    esac ;;
  zenity) echo "$PICK"; exit "${CANCEL:-0}" ;;
  xmessage) echo "dialog" >"$TEST/result"; exit "${CHOICE:-0}" ;;
  xfce4-popup-applicationsmenu) exit 1 ;;
  xrandr)
    [[ -s $TEST/output ]] || exit 1
    echo "$(<"$TEST/output") connected 720x1600+0+0"
    echo "VNC-2 connected 800x600+0+0" ;;
  xfconf-query)
    if [[ $2 == xfce4-panel && ${3-} == -lv ]]; then
        echo "/panels/panel-1/length         $(<"$TEST/length").000000"
        echo "/panels/panel-1/position       ${POSITION:-$(<"$TEST/position")}"
        echo "/panels/panel-1/position-locked true"
        echo "/panels/panel-1/size           48"
        echo "/plugins/plugin-1/button-title Debian"
        echo "/plugins/plugin-1/button-icon  /usr/share/pixmaps/debian-logo.png"
        if [[ -s $TEST/managed ]]; then echo "/penguinshell/inset $(<"$TEST/managed")"; fi
    elif [[ $2 == xfce4-panel ]]; then
        case "$4" in
          /panels/panel-1/length) echo "${!#}" >"$TEST/length" ;;
          /panels/panel-1/position) echo "${!#}" >"$TEST/position" ;;
          /penguinshell/inset)
            if [[ $5 == -r ]]; then : >"$TEST/managed"; else echo "${!#}" >"$TEST/managed"; fi ;;
        esac
    elif [[ $# == 4 ]]; then
        case "$4" in
          /backdrop/single-workspace-mode) echo "${SINGLE:-true}" ;;
          /backdrop/single-workspace-number) echo "${WORKSPACE:-0}" ;;
          */last-image) echo "${WALL:-}" ;;
          */image-style) echo "${STYLE:-5}" ;;
        esac
    else
        printf '%s %s\n' "$4" "${!#}" >> "$TEST/background"
    fi ;;
  thunar|zathura|mousepad|ristretto|xfce4-appfinder) printf '%s|%s|%s\n' "${0##*/}" "$#" "${1-}" >"$TEST/result" ;;
  xprop)
    if [[ $2 == -spy ]]; then
        if [[ -p $TEST/geometry ]]; then exec cat "$TEST/geometry"; fi
        exit 0
    fi
    if [[ $2 == _NET_CURRENT_DESKTOP ]]; then echo '_NET_CURRENT_DESKTOP(CARDINAL) = 2'; exit; fi
    if [[ ${!#} == _XROOTPMAP_ID ]]; then
        if [[ ! -e $TEST/warming ]]; then
            touch "$TEST/warming"
            echo '_XROOTPMAP_ID(PIXMAP): pixmap id # 0x0'
        else
            echo 'XFDESKTOP_IMAGE_FILE_-1 = "/mnt/desk/wallpaper.svg"'
            echo '_XROOTPMAP_ID: pixmap id # 0x0'
            touch "$TEST/root-painted"
        fi
        exit
    fi
    if [[ -s $TEST/wm ]] && kill -0 "$(<"$TEST/wm")" 2>/dev/null; then
      echo '_NET_SUPPORTING_WM_CHECK(WINDOW): window id # 0x7'
    fi ;;
  xwininfo)
    if [[ -s $TEST/current ]] && kill -0 "$(<"$TEST/current")" 2>/dev/null; then
      echo '"xfce4-panel" 48x1000+0+0'
    fi ;;
  xfce4-panel|xfwm4|xfdesktop|xfsettingsd)
    if [[ ${0##*/} == xfdesktop && ${1-} == --reload ]]; then
        echo reload >>"$TEST/repaints"
        exit
    fi
    if [[ ${0##*/} == xfwm4 || ${0##*/} == xfce4-panel ]]; then
        if [[ ! -e $TEST/${0##*/}.retried ]]; then touch "$TEST/${0##*/}.retried"; exit 1; fi
    fi
    if [[ ${0##*/} == xfwm4 ]]; then echo "$$" >"$TEST/wm"; fi
    if [[ ${0##*/} == xfce4-panel ]]; then
        echo "$$" >>"$TEST/launches"
        echo "$$" >"$TEST/current"
    fi
    exec sleep 30 ;;
esac
STUB
chmod +x "$bin/fixture"
for tool in xdg-user-dir xmessage thunar zathura mousepad ristretto xfce4-popup-applicationsmenu \
        xfce4-appfinder xprop xwininfo xset xrandr xfconf-query \
        xfce4-panel xfwm4 xfdesktop xfsettingsd; do ln -s fixture "$bin/$tool"; done
action() { PATH="$bin" /bin/bash "$DESK/actions-xfce" "$1"; }
action document
[[ $(<"$tmp/result") == "thunar|1|$HOME/Mis documentos" ]]
for verb in downloads desktopfolder; do grep -F "|$verb|" "$DESK/start-xfce" >/dev/null; done
action downloads
[[ $(<"$tmp/result") == "thunar|1|$HOME/Descargas" ]]
action desktopfolder
[[ $(<"$tmp/result") == "thunar|1|$HOME/Mi escritorio" ]]
action apps
[[ $(<"$tmp/result") == "xfce4-appfinder|0|" ]]
CHOICE=11 action pdf
[[ $(<"$tmp/result") == "thunar|1|$HOME/Descargas" ]]
rmdir "$HOME/Descargas"
ln -s "$tmp" "$HOME/Descargas"
CHOICE=11 action pdf
[[ $(<"$tmp/result") == "thunar|1|$HOME" ]]
CHOICE=12 action pdf
[[ $(<"$tmp/result") == 'zathura|0|' ]]
ln -s fixture "$bin/zenity"
export PICK="$HOME/Mis documentos/acta 1; borrador.PdF"
touch "$PICK"
action pdf
[[ $(<"$tmp/result") == "zathura|1|$PICK" ]]
rm "$tmp/result"
CANCEL=1 action pdf
[[ ! -e $tmp/result ]]
touch "$tmp/other.pdf"
PICK="$HOME/Descargas/other.pdf" action pdf
[[ $(<"$tmp/result") == dialog ]]
if action 'pdf; exit 0'; then exit 1; else [[ $? == 2 ]]; fi
echo 'Document and PDF actions passed'

# The administration menu. Servers only come from the user's own configuration
# and whatever is typed must never reach ssh as an option or a command.
ln -s "$(command -v tail)" "$bin/tail"
cat >"$bin/ssh" <<'STUB'
#!/bin/bash
printf '%s|' "$@" >"$TEST/result"
STUB
chmod +x "$bin/ssh"
admin() { rm -f "$tmp/result"; printf -- "$1" | PATH="$bin" /bin/bash "$DESK/admin-xfce" ssh >"$tmp/screen" 2>&1; }
admin 'admin@192.168.1.10:2222\nweb uno\nx'
[[ $(<"$tmp/result") == '-p|2222|-l|admin|--|192.168.1.10|' && ! -e $HOME/.ssh/config ]]
admin 'root@servidor.example\nweb\nx'
[[ $(<"$tmp/result") == '-l|root|--|servidor.example|' ]]
grep -Fx '    HostName servidor.example' "$HOME/.ssh/config"
[[ $(stat -c %a "$HOME/.ssh/config") == 600 ]]
printf 'Host *\n  Port 22\nhost "nas" *.lan !malo\n' >>"$HOME/.ssh/config"
admin '2\nx'
[[ $(<"$tmp/result") == '--|nas|' ]]
grep -F '1  web' "$tmp/screen"
if grep -F '*' "$tmp/screen"; then exit 1; fi
admin 'otro\nweb\nx'
[[ $(grep -c '^Host web$' "$HOME/.ssh/config") == 1 ]]
for bad in '-oProxyCommand=id' 'a b' 'x;id' '$(id)' 'a@-b' 'host:0' 'host:70000' '99'; do
    admin "${bad//%/%%}\\nx" || :
    if [[ -e $tmp/result && $bad != 99 ]]; then echo "Accepted $bad" >&2; exit 1; fi
done
for verb in admin ssh kits sound games; do grep -F "|$verb" "$DESK/start-xfce" >/dev/null; done

# Every word that the panel of the app sends must pass both lists of the guest.
panel="${DESK%/full/*}/main/java/org/nivoshell/penguinshell/ui/desktop/DesktopPanel.kt"
words=$(grep -oE '"(style-[a-z]+|buttons-[a-z]+|wall-[a-z]+)"|(open\([^()]*|guest\(|adjust\()"[a-z-]+"\)' "$panel" | grep -oE '"[a-z-]+"\)?$' | tr -d '")' | sort -u)
(( $(wc -w <<<"$words") >= 18 ))
for verb in $words; do
    grep -E "[ |]$verb[|)]" "$DESK/start-xfce" >/dev/null
    grep -E "[ |]$verb[|)]" "$DESK/actions-xfce" >/dev/null
done

# Windows in a grid never overlap, never leave holes and stay on the screen.
python3 -IB - "$DESK/arrange.py" <<'PY'
import importlib.util, sys
spec = importlib.util.spec_from_file_location("arrange", sys.argv[1])
arrange = importlib.util.module_from_spec(spec)
spec.loader.exec_module(arrange)
for area in ((0, 48, 1440, 600), (0, 48, 648, 1392), (13, 48, 801, 333)):
    for count in range(1, 10):
        cells = arrange.cells(count, area)
        assert len(cells) == count
        assert sum(w * h for _, _, w, h in cells) == area[2] * area[3]
        for i, (x, y, w, h) in enumerate(cells):
            assert area[0] <= x and area[1] <= y and x + w <= area[0] + area[2] and y + h <= area[1] + area[3]
            for a, b, c, d in cells[:i]:
                assert x >= a + c or a >= x + w or y >= b + d or b >= y + h
assert arrange.cells(4, (0, 48, 1440, 600))[3] == (720, 348, 720, 300)
# Above the keyboard: move first, shrink only when there is no other way.
assert arrange.inside((10, 100, 300, 200), (0, 48, 800, 300)) == (10, 100, 300, 200)
assert arrange.inside((10, 300, 300, 200), (0, 48, 800, 300)) == (10, 148, 300, 200)
assert arrange.inside((-20, 60, 900, 600), (0, 48, 800, 300)) == (0, 48, 800, 300)
PY

# Links. Only web addresses reach Android, whole and one per line, and a
# program is never blocked because nobody is looking at the desktop.
if [[ ! -x /usr/bin/firefox && ! -x /usr/bin/chromium && ! -x /usr/bin/firefox-esr ]]; then
    (
        export DESK_REAL=$DESK DESK="$tmp/linkdesk"
        mkdir "$DESK"
        ! bash "$DESK_REAL/browse-xfce" https://example.org/ 2>/dev/null
        mkfifo "$DESK/links"
        exec 6<>"$DESK/links"
        for bad in 'file:///etc/passwd' 'intent://x' 'https://a b' $'https://a\nhttps://b' 'https://ñ.example' "https://$(printf 'a%.0s' {1..2001})"; do
            ! bash "$DESK_REAL/browse-xfce" "$bad" 2>/dev/null
        done
        timeout 5 bash "$DESK_REAL/browse-xfce" 'https://example.org/a?b=1#c'
        IFS= read -r -t 2 -u 6 line
        [[ $line == 'https://example.org/a?b=1#c' ]]
        ! read -r -t .1 -u 6 line
    )
fi
rm "$bin/ssh"
echo 'Server list, saved names and rejected destinations passed'

# Sound and browser. Every package exists in Debian and nothing else is accepted.
if bash "$DESK/programs-xfce" 'sound;id' 2>/dev/null; then exit 1; else [[ $? == 2 ]]; fi
names=$(sed -nE 's/^ *(sound|browser)\) names=\((.*)\) ;;/\2/p' "$DESK/programs-xfce" | tr ' ' '\n')
(( $(wc -l <<<"$names") == 10 ))
for package in $names; do grep -P "^\Q$package\E\t" packaging/programs.tsv >/dev/null; done
grep -E '^ +programs\) ' "$DESK/start-xfce" >/dev/null
# They appear once on the panel, next to the other launchers and to the clock.
dress=$tmp/dress
mkdir -p "$dress/xfce4/panel/plugins" "$dress/config/xfce4" "$dress/run" "$dress/bin"
sed "s@/usr/bin/@$dress/@g; s@'/usr/lib/\*/xfce4@'$dress/xfce4@" "$DESK/dress-xfce" >"$dress/script"
touch "$dress/xfce4/panel/plugins/libpulseaudio-plugin.so"
cat >"$dress/bin/xfconf-query" <<'STUB'
#!/bin/bash
[[ $1 == -c && $2 == xfce4-panel ]] || exit 9
shift 2
case "$1 ${2-}" in
  '-lv ') cat "$PANEL.all" ;;
  '-n -p') printf '%s %s\n' "$3" "${!#}" >>"$PANEL.all" ;;
  '-p /panels/panel-1/plugin-ids')
    if (( $# == 2 )); then echo 'The value is an array:'; cat "$PANEL.ids"; exit; fi
    shift 3
    while (( $# )); do echo "$4"; shift 4; done >"$PANEL.ids" ;;
  *) exit 9 ;;
esac
STUB
printf '#!/bin/bash\necho "$1" >>"$PANEL.restarts"\n' >"$dress/bin/xfce4-panel"
chmod +x "$dress/bin/"*
export PANEL=$dress/panel
dress_up() { XDG_CONFIG_HOME="$dress/config" XDG_RUNTIME_DIR="$dress/run" PATH="$dress/bin:$PATH" bash "$dress/script"; }
printf '%s\n' 1 2 3 5 8 9 >"$PANEL.ids"
printf '/plugins/plugin-%s\n' '1       applicationsmenu' '2  launcher' '2/items  <<UNSUPPORTED>>' \
    '3  launcher' '5  tasklist' '8  clock' '9  windowmenu' >"$PANEL.all"
dress_up
[[ ! -e $PANEL.restarts ]]
touch "$dress/firefox-esr" "$dress/pulseaudio"
chmod +x "$dress/firefox-esr" "$dress/pulseaudio"
python3 -c 'import socket,sys; socket.socket(socket.AF_UNIX).bind(sys.argv[1])' "$dress/run/pulse.sock"
dress_up
[[ $(paste -sd' ' "$PANEL.ids") == '1 2 3 10 5 11 8 9' ]]
grep -Fx '/plugins/plugin-10/items firefox-esr.desktop' "$PANEL.all" >/dev/null
grep -Fx '/plugins/plugin-11 pulseaudio' "$PANEL.all" >/dev/null
# Removed by the user: it does not come back.
printf '%s\n' 1 2 3 5 8 9 >"$PANEL.ids"
dress_up
[[ $(paste -sd' ' "$PANEL.ids") == '1 2 3 5 8 9' && $(wc -l <"$PANEL.restarts") == 1 ]]
echo 'Sound, browser and their place on the panel passed'

# Games. The first configuration of RetroArch appears once and is then the user's.
mkdir "$tmp/games"
sed "s@/usr/bin/@$tmp/games/@g; s@/etc/retroarch.cfg@$tmp/games/base.cfg@g" "$DESK/game-xfce" >"$tmp/games/juego"
printf '# note\nmenu_driver = "xmb"\nlibretro_directory = "/cores"\n' >"$tmp/games/base.cfg"
printf '#!/bin/bash\nprintf "%%s|" "$@" >"$TEST/result"\n' >"$tmp/games/program"
chmod +x "$tmp/games/juego" "$tmp/games/program"
mkdir "$tmp/games/bin"
ln -s ../juego "$tmp/games/bin/retroarch"
ln -s program "$tmp/games/retroarch"
if bash "$tmp/games/juego" 2>/dev/null; then exit 1; else [[ $? == 2 ]]; fi
bash "$tmp/games/juego" "$tmp/games/program" 'a b' '$(id)'
[[ $(<"$tmp/result") == 'a b|$(id)|' ]]
bash "$tmp/games/bin/retroarch" --verbose
[[ $(<"$tmp/result") == '--verbose|' ]]
config=$XDG_CONFIG_HOME/retroarch/retroarch.cfg
[[ $(grep -c '^menu_driver' "$config") == 1 ]]
grep -Fx 'input_joypad_driver = "sdl2"' "$config" >/dev/null
grep -Fx 'libretro_directory = "/cores"' "$config" >/dev/null
echo mine >"$config"
bash "$tmp/games/bin/retroarch"
[[ $(<"$config") == mine ]]
# Every kit names real packages of the catalog, when it is at hand.
kits=$(sed -n '/^while :/,$p' "$DESK/games-xfce" | sed -zE "s/\\\\\n//g" | sed -nE "s/^ *[0-9]+\) kit '[^']*' '[^']*' (.*) ;;/\1/p")
(( $(wc -l <<<"$kits") == 7 ))
catalog="$DESK/../packages-arm64.txt"
if [[ -f $catalog ]]; then for package in $kits; do grep -Fx "$package" "$catalog" >/dev/null; done; fi
echo 'Game launcher, first configuration and kits passed'

mkdir -p "$XDG_CONFIG_HOME/xfce4"
echo VNC-0 > "$tmp/output"
init_wall() { PATH="$bin" /bin/bash "$DESK/backdrop-xfce" init; }
WALL="$HOME/photo.jpg" init_wall
[[ ! -e $tmp/background ]]
PATH="$bin" /bin/bash "$DESK/backdrop-xfce" fresh
base=/backdrop/screen0/monitorVNC-0/workspace
grep -Fx "${base}0/image-style 5" "$tmp/background"
grep -Fx "${base}0/last-image $DESK/wallpaper.svg" "$tmp/background"
: >"$tmp/background"
WALL="$DESK/tide.svg" init_wall
WALL="$HOME/photo.jpg" STYLE=1 init_wall
WALL="$DESK/tide.svg" STYLE=4 init_wall
[[ ! -s $tmp/background ]]
rm "$XDG_CONFIG_HOME/xfce4/.penguin-cover-v2"
WALL="$DESK/tide.svg" STYLE=4 init_wall
grep -Fx "${base}0/image-style 5" "$tmp/background"
grep -Fx "${base}0/last-image $DESK/tide.svg" "$tmp/background"
for choice in wallpaper tide dusk aurora eclipse; do
    SINGLE=false action "wall-$choice"
    grep -Fx "${base}2/last-image $DESK/$choice.svg" "$tmp/background"
done
WORKSPACE=3 action wall-dusk
grep -Fx "${base}3/last-image $DESK/dusk.svg" "$tmp/background"
echo '../bad' >"$tmp/output"
if action wall-tide; then exit 1; fi
rm "$tmp/output"
echo 'Zoom, active workspaces and personal wallpaper preservation passed'

# The listener must be idle at rest. Coalesce pending geometry notifications
# and avoid a second refresh if Xfdesktop has already painted the new size.
mkfifo "$tmp/geometry"
exec 7<>"$tmp/geometry"
PATH="$bin" /bin/bash "$DESK/backdrop-xfce" watch "$$" 7>&- &
watcher=$!
size_event() { echo "_NET_DESKTOP_GEOMETRY(CARDINAL) = $1" >&7; }
size_event '720, 1600'
echo '_XROOTPMAP_ID(PIXMAP): pixmap id # 0x1234' >&7
size_event '720, 696'
size_event '1600, 720'
size_event '720, 1600'
echo '_XROOTPMAP_ID(PIXMAP): pixmap id # 0x4444' >&7
for i in {1..70}; do [[ -s $tmp/repaints ]] && break; sleep .03; done
[[ $(<"$tmp/repaints") == reload ]]
size_event '720, 1600'
size_event '1600, 720'
echo '_XROOTPMAP_ID(PIXMAP): pixmap id # 0x5678' >&7
sleep .6
[[ $(<"$tmp/repaints") == reload ]]
size_event '720, 1320'
echo '_XROOTPMAP_ID(PIXMAP): pixmap id # 0x0' >&7
sleep .6
size_event '1280, 720'
echo '_XROOTPMAP_ID(PIXMAP): pixmap id # 0x0' >&7
sleep .6
[[ $(<"$tmp/repaints") == reload ]]
size_event '720, 1000'
for i in {1..70}; do [[ $(wc -l <"$tmp/repaints") == 2 ]] && break; sleep .03; done
[[ $(wc -l <"$tmp/repaints") == 2 ]]
kill "$watcher"
wait "$watcher"
unset watcher
exec 7>&-
rm "$tmp/geometry"
echo 'One repaint per stalled resize or burst, no duplicate native repaint passed'

inset() { PATH="$bin" /bin/bash "$DESK/panel-xfce" "$1"; }
echo 100 >"$tmp/length"
echo 'p=6;x=0;y=0' >"$tmp/position"
POSITION='p=10;x=0;y=0' inset panel-inset-8-0
[[ $(<"$tmp/length") == 100 ]]
inset panel-inset-5-9
[[ $(<"$tmp/length") == 82 && $(<"$tmp/position") == 'p=9;x=0;y=0' ]]
inset panel-inset-8-0
[[ $(<"$tmp/length") == 92 && $(<"$tmp/position") == 'p=2;x=0;y=0' ]]
inset panel-inset-0-6
[[ $(<"$tmp/length") == 94 && $(<"$tmp/position") == 'p=6;x=0;y=0' ]]
inset panel-inset-0-0
[[ $(<"$tmp/length") == 100 && $(<"$tmp/position") == 'p=6;x=0;y=0' && ! -s $tmp/managed ]]
inset panel-inset-0-6
echo 74 >"$tmp/length"
inset panel-inset-0-0
inset panel-inset-6-0
[[ $(<"$tmp/length") == 74 && ! -s $tmp/managed ]]
for bad in 08-0 31-0 0-31 0--1 0-0-0 0-0-2049 '8-0;exit' '0-0 '; do
    if inset "panel-inset-$bad"; then exit 1; else [[ $? == 2 ]]; fi
done
echo 'Side cutouts, rotation, restoration and manual layout changes passed'

# Exercise the exact argument handling with an inert substitute for Debian
# Office. No user or system packages are changed.
sed "s@/usr/bin/@$tmp/office/@g; s@/usr/lib/libreoffice/program/@$tmp/office/@g" "$DESK/office-xfce" >"$bin/libreoffice"
mkdir "$tmp/office"
ln -s libreoffice "$bin/ps-open"
chmod +x "$bin/libreoffice"
open_file() { PATH="$bin" "$bin/ps-open" "$@"; }
open_file "$PICK"
[[ $(<"$tmp/result") == "zathura|1|$PICK" ]]
open_file "$HOME"
[[ $(<"$tmp/result") == "thunar|1|$HOME" ]]
touch "$HOME/-foto 1.png" "$HOME/una nota.txt" "$HOME/archivo.desktop"
(cd "$HOME" && open_file '-foto 1.png')
[[ $(<"$tmp/result") == "ristretto|1|$HOME/-foto 1.png" ]]
open_file "$HOME/una nota.txt"
[[ $(<"$tmp/result") == "mousepad|1|$HOME/una nota.txt" ]]
rm "$tmp/result"
for file in "$HOME/archivo.desktop" "$HOME/Descargas/other.pdf" "$HOME/no existe" 'https://example.invalid'; do
    if open_file "$file" 2>/dev/null; then exit 1; fi
done
if open_file --basic "$PICK" 2>/dev/null; then exit 1; fi
[[ ! -e $tmp/result ]]
cat >"$tmp/office/libreoffice" <<'STUB'
#!/bin/bash
set -eu
[[ $SAL_DISABLESKIA:$SAL_DISABLE_OPENCL:$SAL_DISABLEGL == 1:1:1 ]]
printf '%s\n' "$@"
STUB
ln -s libreoffice "$tmp/office/soffice.bin"
chmod +x "$tmp/office/libreoffice"
for part in writer calc impress draw; do
    ln -s libreoffice "$tmp/office/lo$part"
    ln -s libreoffice "$bin/lo$part"
    [[ $("$bin/lo$part" "$PICK") == "$(printf '%s\n' --nologo "--$part" "$PICK")" ]]
done
[[ $("$bin/libreoffice") == $'--nologo\n--writer' ]]
[[ $("$bin/libreoffice" --headless --convert-to pdf "$PICK") == "$(printf '%s\n' --nologo --headless --convert-to pdf "$PICK")" ]]
for pair in docx:writer XLSX:calc odp:impress odg:draw; do
    file="$HOME/Acta 1; borrador.${pair%:*}"
    touch "$file"
    expected=$(printf '%s\n' --nologo "--${pair#*:}" "$file")
    [[ $(open_file "$file") == "$expected" ]]
    [[ $(open_file --basic "$file") == "-env:UserInstallation=file://$HOME/.config/penguinshell-office"$'\n'"$expected" ]]
done
echo 'Office module commands and conversion arguments passed'

# Simulate a customised, vertical panel. Two failures should restart it.
# A third must neither loop forever nor bring down the user's session.
conf="$XDG_CONFIG_HOME/xfce4/xfconf/xfce-perchannel-xml"
mkdir -p "$conf" "$XDG_DATA_HOME/icons/hicolor/scalable/apps"
touch "$XDG_DATA_HOME/icons/hicolor/scalable/apps/.ps-v3" "$XDG_CONFIG_HOME/user-dirs.dirs"
echo custom >"$conf/xfce4-panel.xml"
PATH="$bin" /bin/bash "$DESK/session-xfce" &
session=$!
wait_for_panel() {
    local previous=$1
    for i in {1..100}; do
        kill -0 "$session"
        if [[ -f $XDG_RUNTIME_DIR/panel && -s $tmp/current && $(<"$tmp/current") != "$previous" ]]; then return 0; fi
        sleep .05
    done
    echo 'Timed out waiting for panel' >&2
    return 1
}
wait_for_panel none
[[ -e $tmp/root-painted && $(<"$XDG_RUNTIME_DIR/panel") == painted ]]
[[ -s $tmp/wm && -e $tmp/xfwm4.retried && -e $tmp/xfce4-panel.retried ]]
for attempt in 1 2; do
    panel=$(<"$tmp/current")
    kill "$panel"
    wait_for_panel "$panel"
done
kill "$(<"$tmp/current")"
sleep .3
kill -0 "$session"
[[ $(wc -l <"$tmp/launches") == 3 ]]
[[ $(<"$conf/xfce4-panel.xml") == custom ]]
kill "$session"
wait "$session"
unset session
echo 'Vertical panel, bounded recovery and shutdown passed'
