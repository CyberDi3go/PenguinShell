/*
 * Terminal Launcher
 * Copyright (C) 2026 Terminal Launcher contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package org.nivoshell.penguinshell.full.linux

/**
 * Programas de Linux que todavía no están: `tl-need` dice qué paquete de Debian los trae, pregunta y
 * los instala con el apt de verdad. Sin una respuesta de la persona no se instala nada.
 */
object MissingPrograms {
    const val SCRIPT_NAME = "tl-need"

    /** programa(s) → paquetes. El primero es obligatorio; los demás se añaden solo si existen. */
    val PACKAGES: List<Pair<String, String>> = listOf(
        "vim|vi|vimdiff" to "vim", "nvim" to "neovim", "emacs" to "emacs-nox", "python|python3" to "python3",
        "pip|pip3" to "python3-pip", "node|nodejs" to "nodejs", "man|apropos|whatis" to "man-db",
        "ssh|scp|sftp|ssh-keygen|ssh-copy-id|ssh-add|ssh-agent" to "openssh-client", "sshd" to "openssh-server",
        "top|ps|free|pgrep|pkill|watch|uptime|vmstat|w|pidof" to "procps", "killall|pstree|fuser" to "psmisc",
        "dig|nslookup|delv" to "bind9-dnsutils", "host" to "bind9-host", "ping" to "iputils-ping", "arping" to "iputils-arping",
        "tracepath" to "iputils-tracepath", "nc|netcat" to "netcat-openbsd", "ncat" to "ncat", "mtr" to "mtr-tiny",
        "ip|ss|bridge|tc" to "iproute2", "ifconfig|netstat|route|arp" to "net-tools", "7z|7za|7zz" to "7zip", "rg" to "ripgrep",
        "fd|fdfind" to "fd-find", "bat|batcat" to "bat", "gcc|g++|cc|make" to "build-essential", "ab" to "apache2-utils",
        "htpasswd" to "apache2-utils", "psql|pg_dump" to "postgresql-client", "mysql|mysqldump|mariadb" to "mariadb-client",
        "redis-cli" to "redis-tools", "java" to "default-jre-headless", "javac" to "default-jdk-headless", "go" to "golang-go",
        "rustc|cargo" to "cargo", "php" to "php-cli", "crontab|cron" to "cron", "gpg" to "gnupg", "xz" to "xz-utils",
        "uuidgen" to "uuid-runtime", "cal|ncal" to "ncal", "neofetch|screenfetch" to "fastfetch", "banner" to "sysvbanner",
        "fortune" to "fortune-mod fortunes-min fortunes-es", "cowsay|cowthink" to "cowsay", "pipes|pipes.sh" to "pipes-sh",
        "ansible|ansible-playbook" to "ansible-core", "http|https" to "httpie", "sar|iostat|mpstat" to "sysstat",
        "tshark" to "tshark", "mosh" to "mosh", "smbclient" to "smbclient", "ldapsearch" to "ldap-utils", "snmpwalk|snmpget" to "snmp",
        "ipcalc" to "ipcalc", "wakeonlan" to "wakeonlan", "convert|magick" to "imagemagick", "locate|updatedb" to "plocate",
        "chsh|passwd|useradd|usermod" to "passwd", "setfacl|getfacl" to "acl",
    )

    /** El propio paquete se llama igual que el programa: no hace falta preguntarle nada a apt. */
    val SAME_NAME = listOf(
        "btop", "htop", "atop", "cmatrix", "figlet", "toilet", "lolcat", "sl", "cbonsai", "tty-clock", "fastfetch", "bc", "dc",
        "time", "info", "less", "nano", "micro", "git", "curl", "wget", "tmux", "screen", "rsync", "jq", "yq", "tree", "ncdu",
        "traceroute", "nmap", "whois", "telnet", "tcpdump", "iperf3", "socat", "lsof", "strace", "ltrace", "gdb", "file", "zip",
        "unzip", "openssl", "sqlite3", "ffmpeg", "ranger", "mc", "lynx", "w3m", "neomutt", "shellcheck", "ansible-lint", "fzf",
        "zsh", "fish", "ruby", "perl", "cmake", "clang", "rclone", "restic", "borgbackup", "nethogs", "iftop", "iotop", "bmon",
        "pv", "parallel", "entr", "direnv", "httping", "gawk", "bsdgames", "asciinema", "stress-ng",
    )

    private val SAFE = Regex("[a-z0-9][a-z0-9.+ -]*")

    fun packagesFor(program: String): String? =
        PACKAGES.firstOrNull { program in it.first.split('|') }?.second ?: program.takeIf { it in SAME_NAME }

    val SCRIPT: String by lazy {
        require(PACKAGES.all { SAFE.matches(it.second) && Regex("[A-Za-z0-9._+|-]+").matches(it.first) })
        TEMPLATE.replace("@MAP@", PACKAGES.joinToString("\n") { (names, p) -> "    $names) echo '$p';;" } +
            "\n    " + SAME_NAME.joinToString("|") + ") echo \"¤1\";;").replace('¤', '$')
    }

    private const val TEMPLATE = """#!/bin/bash
# PenguinShell: propone instalar el programa de Debian que falta y lo ejecuta. Se reescribe al arrancar Linux.
# tl-need programa [argumentos...]      lo ejecuta, instalándolo antes si hace falta
# tl-need --ensure programa...          solo comprueba que estén (pregunta una vez por todos)
PATH="¤PATH:/usr/local/sbin:/usr/sbin:/sbin:/usr/local/games:/usr/games"
export PATH
package_of() {
  case "¤1" in
@MAP@
  esac
}
say() { printf '%s\n' "¤*" >&2; }
installable() { apt-cache policy -- "¤1" 2>/dev/null | grep -q '^  Candidate: [0-9]'; }
lists_ready() { [ -n "¤(find /var/lib/apt/lists -maxdepth 1 -name '*_Packages*' -mtime -14 -print -quit 2>/dev/null)" ]; }
ask() {
  [ -t 0 ] && [ -t 2 ] || return 1
  printf '%s [S/n] ' "¤1" >&2
  local answer
  read -r answer || { echo >&2; return 1; }
  case "¤answer" in [nN]*) return 1;; esac
}
install_all() {
  local root=() wanted=() first=1 p
  [ "¤(id -u)" -eq 0 ] || root=(sudo)
  if ! lists_ready; then
    say 'Actualizando la lista de programas de Debian…'
    "¤{root[@]}" apt-get update -q >&2 || { say 'No se pudo descargar la lista. Comprueba la conexión, o escribe: linux red on'; return 1; }
  fi
  for p in "¤@"; do
    # Los nombres con «?» delante son complementos: si Debian no los tiene, se sigue sin ellos.
    case "¤p" in \?*) p="¤{p#\?}"; installable "¤p" || continue;; esac
    wanted+=("¤p")
  done
  "¤{root[@]}" env DEBIAN_FRONTEND=noninteractive apt-get install -y --no-install-recommends -- "¤{wanted[@]}" >&2 ||
    { say 'No se ha podido instalar. Arriba está el motivo.'; return 1; }
  hash -r
}
expand() { # «a b c» → «a ?b ?c»
  local first=1 w
  for w in ¤1; do if [ ¤first = 1 ]; then echo "¤w"; first=0; else echo "?¤w"; fi; done
}

if [ "¤1" = --ensure ]; then
  shift
  missing=() packages=()
  for name in "¤@"; do
    type -P -- "¤name" >/dev/null && continue
    missing+=("¤name")
    while read -r p; do packages+=("¤p"); done < <(expand "¤(package_of "¤name")")
  done
  [ "¤{#missing[@]}" -eq 0 ] && exit 0
  ask "Hace falta instalar en Debian: ¤{missing[*]}. ¿Lo instalo ahora?" || { say "Sin ¤{missing[*]} no se puede hacer."; exit 127; }
  install_all "¤{packages[@]}" || exit 1
  exit 0
fi

name="¤1"
[ -n "¤name" ] || { say 'uso: tl-need programa [argumentos]'; exit 2; }
shift
found=¤(type -P -- "¤name") && exec "¤found" "¤@"
case "¤name" in
  systemctl|service|journalctl|reboot|shutdown|poweroff|halt)
    say "¤name: aquí no hay systemd. Arranca los programas directamente; más detalles: tl-limits"; exit 127;;
  docker|podman|dockerd)
    say "¤name: Android no permite contenedores dentro de una app. Puedes usarlo en tus servidores con: srv"; exit 127;;
  */*) say "bash: ¤name: no existe el fichero o el directorio"; exit 127;;
esac
packages=¤(package_of "¤name")
# Ni conocido ni instalado: antes de preguntar a apt, puede ser el nombre de una app del móvil.
if [ -z "¤packages" ] && [ "¤{TL_APPS-}" = 1 ] && [ -x /usr/local/bin/tl-android ]; then
  /usr/local/bin/tl-android app "¤name" "¤@" 2>/dev/null && exit 0
fi
if [ -z "¤packages" ] && [[ "¤name" =~ ^[a-z0-9][a-z0-9.+-]+¤ ]] && installable "¤name"; then packages="¤name"; fi
if [ -z "¤packages" ]; then say "bash: ¤name: orden no encontrada"; exit 127; fi
main=¤{packages%% *}
if ! [ -t 0 ] || ! [ -t 2 ]; then
  say "¤name: no está instalado. Instálalo con: sudo apt install ¤main"; exit 127
fi
ask "¤name no está instalado en Debian. ¿Lo instalo ahora (paquete ¤main)?" ||
  { say "Cuando quieras: sudo apt install ¤main"; exit 127; }
mapfile -t list < <(expand "¤packages")
install_all "¤{list[@]}" || exit 1
found=¤(type -P -- "¤name") && exec "¤found" "¤@"
# El programa se llama de otra manera dentro del paquete (neofetch → fastfetch, fd → fdfind).
mapfile -t names < <(dpkg -L "¤main" 2>/dev/null | grep -E '^/usr/(local/)?(s?bin|games)/[^/]+¤' | sed 's|.*/||')
if [ "¤{#names[@]}" -eq 1 ]; then say "En Debian se llama ¤{names[0]}."; exec "¤{names[0]}" "¤@"; fi
say "Instalado ¤main. Programas que trae: ¤{names[*]:-ninguno}"
"""

    /** Lo que hace bash cuando no encuentra una orden: solo en una terminal con una persona delante. */
    val HANDLER: String = (
        "# PenguinShell: si falta un programa, propone instalarlo.\n" +
        "if [ -n \"¤BASH_VERSION\" ]; then\n" +
        "  command_not_found_handle() {\n" +
        "    if [ -x /usr/local/bin/tl-need ]; then\n" +
        "      case ¤- in *i*) TL_APPS=1 /usr/local/bin/tl-need \"¤@\";; *) /usr/local/bin/tl-need \"¤@\" </dev/null;; esac\n" +
        "      return ¤?\n" +
        "    fi\n" +
        "    printf 'bash: %s: orden no encontrada\\n' \"¤1\" >&2\n" +
        "    return 127\n" +
        "  }\n" +
        "  # Los programas que piden abrir una página usan el navegador del móvil.\n" +
        "  if [ -z \"¤{DISPLAY-}\" ] && [ -z \"¤{BROWSER-}\" ]; then export BROWSER=browse; fi\n" +
        "fi\n").replace('¤', '$')
}
