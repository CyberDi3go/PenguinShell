/*
 * Terminal Launcher
 * Copyright (C) 2026 Terminal Launcher contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package org.nivoshell.penguinshell.full.linux

/**
 * `red`: atajos en español para los programas de red de Debian. No calcula nada por su cuenta: enseña la
 * orden que ejecuta (en gris) y su salida, de modo que también sirve para aprenderla y copiarla.
 */
object RedScript {
    val SCRIPT: String by lazy { TEMPLATE.replace("@HELP@", org.nivoshell.penguinshell.sysadmin.NetHelp.LINES.joinToString("\n")).replace('¤', '$') }

    private const val TEMPLATE = """#!/bin/bash
# PenguinShell: atajos de red con programas reales de Debian. Se reescribe al arrancar Linux.
PATH="¤PATH:/usr/local/sbin:/usr/sbin:/sbin"
common=21,22,25,53,80,110,143,443,445,465,587,993,1433,3000,3306,3389,5432,5900,6379,8006,8080,8443,9090,9100,27017
if [ -t 1 ]; then dim=¤'\e[2m' bold=¤'\e[1m' green=¤'\e[32m' yellow=¤'\e[33m' red=¤'\e[31m' off=¤'\e[0m'
else dim= bold= green= yellow= red= off=; fi
say() { printf '%s\n' "red: ¤*" >&2; }
bad() { say "¤@"; exit 2; }
need() { tl-need --ensure "¤@" || exit 127; }
shown() { local q; printf -v q ' %q' "¤@"; printf '%s\n' "¤{dim}\¤¤q¤off"; }
run() { shown "¤@"; "¤@"; }
title() { printf '\n%s%s%s\n' "¤bold" "¤1" "¤off"; }
host_of() { # «https://ejemplo.com:8443/x» → ejemplo.com
  local h=¤1
  case "¤h" in *://*) h=¤{h#*://}; h=¤{h%%/*}; h=¤{h##*@};; *) h=¤{h%/};; esac
  case "¤h" in \[*\]*) h=¤{h#\[}; h=¤{h%%\]*};; *:*:*) ;; *:*) h=¤{h%%:*};; esac
  case "¤h" in ''|-*|*[!A-Za-z0-9._:%-]*) return 1;; esac
  printf '%s' "¤h"
}
port_of() { # «ejemplo.com:8443» → 8443
  local h=¤{1#*://}; h=¤{h%%/*}
  case "¤h" in *\]:*) printf '%s' "¤{h##*\]:}";; *:*:*) ;; *:*) printf '%s' "¤{h##*:}";; esac
}
service() { # Debian mínimo no trae /etc/services
  local n; n=¤(getent services "¤1/tcp" 2>/dev/null | cut -d' ' -f1)
  [ -n "¤n" ] || case "¤1" in 21) n=ftp;; 22) n=ssh;; 25|465|587) n=correo;; 53) n=dns;; 80|8080) n=web;; 110) n=pop3;; 143|993) n=imap;;
    443|8443) n='web segura';; 445) n='archivos Windows';; 1433) n='SQL Server';; 3306) n=MySQL;; 3389) n='escritorio Windows';; 5432) n=PostgreSQL;;
    5900) n=VNC;; 6379) n=Redis;; 8006) n=Proxmox;; 9090) n=Cockpit;; 9100) n=impresora;; 27017) n=MongoDB;; esac
  printf '%s' "¤n"
}
is_ip() { [[ ¤1 =~ ^[0-9.]+¤ || ¤1 == *:*:* ]]; }

do_ping() { run ping -c "¤{2:-4}" -W 3 -- "¤1"; }
do_dns() {
  local h=¤1 server=() types=() t; shift
  if is_ip "¤h"; then run dig +short -x "¤h"; return; fi
  for t in "¤@"; do
    case "¤t" in @*) host_of "¤{t#@}" >/dev/null || bad "servidor no válido: ¤t"; server=("¤t");;
      *[!A-Za-z0-9]*) bad "tipo de registro no válido: ¤t";; *) types+=("¤{t^^}");; esac
  done
  [ "¤{#types[@]}" -gt 0 ] || types=(A AAAA)
  local ask=(); for t in "¤{types[@]}"; do ask+=("¤h" "¤t"); done
  local out; shown dig +noall +answer "¤{server[@]}" "¤{ask[@]}"
  out=¤(dig +noall +answer "¤{server[@]}" "¤{ask[@]}") || { printf '%s\n' "¤out"; return 1; }
  if [ -n "¤out" ]; then printf '%s\n' "¤out"; else echo "Sin registros ¤{types[*]}."; return 1; fi
}
do_ports() {
  local h=¤1 list=() part a b p
  local IFS=', '
  for part in ¤{2:-¤common}; do
    a=¤{part%%-*} b=¤{part##*-}
    [[ ¤a =~ ^[0-9]{1,5}¤ && ¤b =~ ^[0-9]{1,5}¤ ]] && ((a>=1 && b<=65535 && a<=b && b-a<1024)) || bad "puertos no válidos: ¤part. Ejemplo: 22,80,8000-8010"
    for ((p=a; p<=b; p++)); do list+=("¤p"); done
  done
  unset IFS
  [ "¤{#list[@]}" -le 1024 ] || bad 'como mucho 1024 puertos de una vez'
  # Todos a la vez, de 32 en 32, con el nc de verdad.
  printf '%s\n' "¤{dim}\¤ nc -z -v -w 2 ¤h <puerto>  (¤{#list[@]} puertos)¤off"
  local open
  open=¤(printf '%s\n' "¤{list[@]}" | xargs -P 32 -I{} sh -c 'nc -z -w 2 -- "¤1" "¤2" >/dev/null 2>&1 && echo "¤2"' sh "¤h" {} | sort -n)
  for p in ¤open; do printf '%s●%s %-6s %s\n' "¤green" "¤off" "¤p" "¤(service "¤p")"; done
  printf '%s abiertos de %s\n' "¤(printf '%s' "¤open" | grep -c .)" "¤{#list[@]}"
  [ -n "¤open" ]
}
do_cert() {
  local h=¤1 p=¤{2:-443} at raw end left
  [[ ¤p =~ ^[0-9]{1,5}¤ ]] || bad "puerto no válido: ¤p"
  at="¤h:¤p"; case "¤h" in *:*) at="[¤h]:¤p";; esac
  shown openssl s_client -connect "¤at" -servername "¤h" -verify_return_error
  raw=¤(timeout 12 openssl s_client -connect "¤at" -servername "¤h" -verify_hostname "¤h" </dev/null 2>/dev/null)
  if ! grep -q 'BEGIN CERTIFICATE' <<<"¤raw"; then say "¤at no presenta ningún certificado"; return 1; fi
  openssl x509 -noout -subject -issuer -startdate -enddate -ext subjectAltName -fingerprint -sha256 <<<"¤raw"
  grep -m1 -E '^ *Protocol *:|^New, TLS' <<<"¤raw" | sed 's/^ *//'
  end=¤(openssl x509 -noout -enddate <<<"¤raw"); end=¤(date -d "¤{end#*=}" +%s) || return 1
  left=¤(( (end - ¤(date +%s)) / 86400 ))
  local check; check=¤(grep -m1 'Verify return code' <<<"¤raw" | sed 's/.*code: //')
  if [ "¤{check%% *}" != 0 ]; then printf '%s● no es de confianza: %s%s\n' "¤red" "¤check" "¤off"; return 1; fi
  if ((left < 0)); then printf '%s● caducó hace %s días%s\n' "¤red" "¤((-left))" "¤off"; return 1
  elif ((left < 21)); then printf '%s● válido, pero caduca en %s días%s\n' "¤yellow" "¤left" "¤off"
  else printf '%s● válido: caduca en %s días%s\n' "¤green" "¤left" "¤off"; fi
}
do_web() {
  local u=¤1; case "¤u" in http://*|https://*) ;; *) u="https://¤u";; esac
  shown curl -sS -o /dev/null -D - "¤u"
  curl -sS -o /dev/null -D - --max-time 15 -w 'DNS %{time_namelookup}s · conexión %{time_connect}s · cifrado %{time_appconnect}s · primera respuesta %{time_starttransfer}s · total %{time_total}s\n' -- "¤u"
}

verb=¤{1,,}
[ ¤# -gt 0 ] && shift
case "¤verb" in
  ''|ayuda|help|-h|--help) cat <<'FIN'
@HELP@
FIN
  exit 0;;
  ip) exec tl-android red ip;;
  subred|subnet) [ -n "¤1" ] || bad 'falta la dirección. Ejemplo: red subred 192.168.1.10/24'
    case "¤*" in -*|*[!0-9./\ ]*) bad "dirección no válida: ¤*";; esac
    need ipcalc; run ipcalc ¤*; exit;;
  encender|wol) [[ ¤1 =~ ^([0-9A-Fa-f]{2}[:-]){5}[0-9A-Fa-f]{2}¤ ]] || bad 'la dirección física tiene la forma AA:BB:CC:DD:EE:FF'
    need wakeonlan; run wakeonlan "¤{1//-/:}"; exit;;
  ping|dns|puertos|ports|cert|web|http)
    [ -n "¤1" ] || bad "falta el equipo. Ejemplo: red ¤verb ejemplo.com"
    target=¤1; shift
    host=¤(host_of "¤target") || bad "dirección no válida: ¤target";;
  *) [ ¤# -eq 0 ] && host=¤(host_of "¤verb") || bad "no conozco «¤verb». Escribe: red ayuda"
    target=¤verb; verb=todo;;
esac
case "¤verb" in
  ping) need ping; do_ping "¤host";;
  dns) need dig; do_dns "¤host" "¤@";;
  puertos|ports) need nc; do_ports "¤host" "¤*";;
  cert) need openssl; do_cert "¤host" "¤{1:-¤(port_of "¤target")}";;
  web|http) need curl; do_web "¤target";;
  todo) need ping dig curl openssl
    title Nombre; do_dns "¤host" || { is_ip "¤host" || getent hosts "¤host" >/dev/null || exit 1; }
    title Ping; do_ping "¤host" 3
    title Web; do_web "¤target"
    title Certificado; do_cert "¤host" "¤(port_of "¤target")";;
esac
"""
}
