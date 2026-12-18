/*
 * Terminal Launcher
 * Copyright (C) 2026 Terminal Launcher contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package org.nivoshell.penguinshell.full.linux

import org.nivoshell.penguinshell.core.Nonce
import org.nivoshell.penguinshell.core.PromptFormat

/**
 * líneas ocultas que el launcher escribe en el PTY. Todas empiezan por espacio
 * (HISTCONTROL=ignorespace: no entran en el historial) y su eco se oculta hasta la siguiente
 * marca válida. El nonce va a una variable NO exportada (`declare +x`): los hijos no la ven en
 * su entorno; nunca se escribe en disco ni en el log.
 *
 * `__tl_mark` (PROMPT_COMMAND) emite la marca de prompt; `__tl_c` responde a TAB: la línea llega
 * en base64 (alfabeto seguro, entre comillas simples), se decodifica a una variable local, se
 * parte con `read -a` (sin expansiones) y, si aun así contiene algo evaluable, se descarta.
 */
object ShellScripts {
 // `¤` = `$` (así el texto de bash no choca con las plantillas de Kotlin).
    private val FUNCS = listOf(
        "__tl_mark() { local __s=¤?; history -a 2>/dev/null;",
        "case \":¤{HISTCONTROL-}:\" in *:ignorespace:*|*:ignoreboth:*) ;; *) HISTCONTROL=\"ignorespace¤{HISTCONTROL:+:¤HISTCONTROL}\";; esac;",
        "printf '\\033]6973;%s;p;%s;%s\\007' \"¤__tl_n\" \"¤__s\" \"¤(printf %s \"¤PWD\" | base64 -w0 2>/dev/null)\"; return ¤__s; };",
 // al salir bash por sí misma (`exit`, `logout`, EOF) avisa con el nonce.
 // Solo el bash interactivo principal (no subshells ni hijos): BASHPID == $$.
        "__tl_x() { local __s=¤?; [ \"¤BASHPID\" = \"¤$\" ] || return ¤__s; printf '\\033]6973;%s;x;%s\\007' \"¤__tl_n\" \"¤__s\"; return ¤__s; };",
        "__tl_c() { local __l=; __l=¤(printf %s \"¤1\" | base64 -d 2>/dev/null) || __l=;",
        "case \"¤__l\" in *['¤`;|&<>(){}\\\\\"!']*|*\\'*|*[[:cntrl:]]*) __l=;; esac;",
        "local -a COMP_WORDS=() COMPREPLY=() __o=(); read -r -a COMP_WORDS <<< \"¤__l\";",
        "[[ -z ¤__l || ¤__l == *' ' ]] && COMP_WORDS+=('');",
        "local COMP_CWORD=¤(( ¤{#COMP_WORDS[@]} - 1 )) COMP_LINE=\"¤__l\" COMP_POINT=¤{#__l} COMP_TYPE=9 COMP_KEY=9 __f= __x=;",
        "local cur=\"¤{COMP_WORDS[COMP_CWORD]}\" prev= cmd=\"¤{COMP_WORDS[0]}\"; (( COMP_CWORD > 0 )) && prev=\"¤{COMP_WORDS[COMP_CWORD-1]}\";",
        "if [[ -z ¤__l ]]; then :; elif (( COMP_CWORD == 0 )); then mapfile -t COMPREPLY < <(compgen -c -- \"¤cur\" 2>/dev/null | sort -u | head -n 200);",
        "else if ! declare -F _comp_load >/dev/null && ! declare -F __load_completion >/dev/null && [[ -r /usr/share/bash-completion/bash_completion ]]; then . /usr/share/bash-completion/bash_completion >/dev/null 2>&1 </dev/null; fi;",
        "if ! complete -p -- \"¤cmd\" >/dev/null 2>&1; then if declare -F _comp_load >/dev/null; then _comp_load -- \"¤cmd\" >/dev/null 2>&1 </dev/null; elif declare -F __load_completion >/dev/null; then __load_completion \"¤cmd\" >/dev/null 2>&1 </dev/null; fi; fi;",
        "__f=¤(complete -p -- \"¤cmd\" 2>/dev/null); if [[ ¤__f =~ -F\\ ([^ ]+) ]]; then __f=¤{BASH_REMATCH[1]}; else __f=; fi;",
        "if [[ -n ¤__f ]]; then \"¤__f\" \"¤cmd\" \"¤cur\" \"¤prev\" >/dev/null 2>&1 </dev/null; fi;",
        "(( ¤{#COMPREPLY[@]} )) || mapfile -t COMPREPLY < <(compgen -f -- \"¤cur\" 2>/dev/null | head -n 200); fi;",
        "for __x in \"¤{COMPREPLY[@]:0:200}\"; do [[ -d ¤__x && ¤__x != */ ]] && __x+=/; __o+=(\"¤__x\"); done;",
        "printf '\\033]6973;%s;c;%s\\007' \"¤__tl_n\" \"¤( (( ¤{#__o[@]} )) && printf '%s\\0' \"¤{__o[@]}\" | base64 -w0 2>/dev/null)\"; };",
 // -d (§24.9): TAB de la UI (LinuxProvider.complete). `¤1` = c|f, `¤2` = la palabra LITERAL en base64:
 // es un dato (se decodifica y solo se pasa a compgen entre comillas), nunca se evalúa. Conserva `¤?` para
 // que la orden siguiente y la marca no vean el código de la consulta. Hasta 199 nombres + marca ^A si hay más.
        "__tl_k() { local __s=¤? __k=¤1 __w= __x __d; __w=¤(printf %s \"¤2\" | base64 -d 2>/dev/null) || __w=; local -a __o=() __r=();",
        "if [[ ¤__k == l ]]; then case \"¤__w\" in *['¤`;|&<>(){}\\\\\"!']*|*\\'*|*[[:cntrl:]]*) ;; *) __tl_l \"¤__w\"; __o=(\"¤{__TL_R[@]}\");; esac; elif [[ ¤__k == c ]]; then mapfile -t __o < <(compgen -c -- \"¤__w\" 2>/dev/null | sort -u | head -n 200); else mapfile -t __o < <(compgen -f -- \"¤__w\" 2>/dev/null | head -n 200); fi;",
        "local __more=0; if (( ¤{#__o[@]} >= 200 )); then __more=1; __o=(\"¤{__o[@]:0:199}\"); fi;",
        "for __x in \"¤{__o[@]}\"; do [[ ¤__x == __tl_* ]] && continue; if [[ ¤__k == f ]]; then __d=¤{__x/#\\~/¤HOME}; [[ -d ¤__d && ¤__x != */ ]] && __x+=/; fi; __r+=(\"¤__x\"); done;",
        "(( __more )) && __r+=(¤'\\001');",
        "printf '\\033]6973;%s;c;%s\\007' \"¤__tl_n\" \"¤( (( ¤{#__r[@]} )) && printf '%s\\0' \"¤{__r[@]}\" | base64 -w0 2>/dev/null)\"; return ¤__s; };",
    ).joinToString(" ").replace('¤', '$')

 /**
 * completion programable con la línea entera. NO va en la línea de arranque (un solo write de más de
 * 4096 bytes se corta en el tty): se define la primera vez que hace falta, en la propia consulta oculta.
 */
    private val LINE_FUNC = listOf(
        "__tl_l() { local __l=¤1 __x __i=0 __c __s __f=; __TL_R=(); local -a COMP_WORDS=() COMPREPLY=();",
        "read -r -a COMP_WORDS <<< \"¤__l\"; [[ -z ¤__l || ¤__l == *' ' ]] && COMP_WORDS+=('');",
        "local COMP_CWORD=¤(( ¤{#COMP_WORDS[@]} - 1 )) COMP_LINE=\"¤__l\" COMP_POINT=¤{#__l} COMP_TYPE=9 COMP_KEY=9;",
        "local cur=\"¤{COMP_WORDS[COMP_CWORD]}\" prev= cmd=\"¤{COMP_WORDS[0]}\"; (( COMP_CWORD > 0 )) && prev=\"¤{COMP_WORDS[COMP_CWORD-1]}\";",
        "if [[ -z ¤__l ]]; then return 0; elif (( COMP_CWORD == 0 )); then mapfile -t COMPREPLY < <(compgen -c -- \"¤cur\" 2>/dev/null | sort -u | head -n 200);",
        "else if ! declare -F _comp_load >/dev/null && ! declare -F __load_completion >/dev/null && [[ -r /usr/share/bash-completion/bash_completion ]]; then . /usr/share/bash-completion/bash_completion >/dev/null 2>&1 </dev/null; fi;",
        "if ! complete -p -- \"¤cmd\" >/dev/null 2>&1; then if declare -F _comp_load >/dev/null; then _comp_load -- \"¤cmd\" >/dev/null 2>&1 </dev/null; elif declare -F __load_completion >/dev/null; then __load_completion \"¤cmd\" >/dev/null 2>&1 </dev/null; fi; fi;",
        "__f=¤(complete -p -- \"¤cmd\" 2>/dev/null); if [[ ¤__f =~ -F\\ ([^ ]+) ]]; then __f=¤{BASH_REMATCH[1]}; else __f=; fi;",
        "if [[ -n ¤__f ]]; then \"¤__f\" \"¤cmd\" \"¤cur\" \"¤prev\" >/dev/null 2>&1 </dev/null; fi;",
        // Algunas funciones de bash-completion devuelven un elemento vacío o cambian cur.
        "if [[ -z \"¤{COMPREPLY[*]// /}\" ]]; then COMPREPLY=(); cur=\"¤{COMP_WORDS[COMP_CWORD]}\"; __i=0; [[ ¤cmd == sudo ]] && __i=1; __c=\"¤{COMP_WORDS[__i]}\"; __s=\"¤{COMP_WORDS[__i+1]}\";",
        "if [[ \"¤__c\" == apt || \"¤__c\" == apt-get || \"¤__c\" == apt-cache ]] && (( COMP_CWORD >= __i + 2 )) && [[ \"¤cur\" != -* ]]; then case \"¤__s\" in install|reinstall|remove|purge|show|policy|depends|rdepends|download|changelog|build-dep|source|madison) mapfile -t COMPREPLY < <({ timeout 3 apt-cache --no-generate pkgnames \"¤cur\" 2>/dev/null || timeout 3 apt-cache pkgnames \"¤cur\" 2>/dev/null; } | sort -u | head -n 200);; esac; fi;",
        "if (( ! ¤{#COMPREPLY[@]} )) && [[ -z ¤__f ]]; then mapfile -t COMPREPLY < <(compgen -f -- \"¤cur\" 2>/dev/null | head -n 200); fi; fi; fi;",
        "for __x in \"¤{COMPREPLY[@]:0:200}\"; do while [[ ¤__x == *' ' ]]; do __x=¤{__x% }; done; [[ -z ¤__x ]] && continue; [[ ¤__x == __tl_* ]] && continue; [[ ¤__f == \"\" && -d ¤{__x/#\\~/¤HOME} && ¤__x != */ ]] && __x+=/; __TL_R+=(\"¤__x\"); done; return 0; };",
    ).joinToString(" ").replace('¤', '$')

 /** Funciones solas (tests contra bash real). */
    val FUNCTIONS: String get() = FUNCS + " " + LINE_FUNC

    private fun prefix() = " __tl_n="

    private fun suffix(cwdB64: String?): String {
        val cd = if (cwdB64 == null) "" else
            " cd -- \"$(printf %s '$cwdB64' | base64 -d 2>/dev/null)\" 2>/dev/null || cd;"
 // Si el HISTCONTROL del usuario no ignoraba líneas con espacio, esta línea ya entró en el
 // historial en memoria: se borra antes del primer `history -a` (nunca llega al disco).
        return "; case \"\$(HISTTIMEFORMAT= history 1 2>/dev/null)\" in *__tl_n=*) history -d -1 2>/dev/null;; esac;" +
            " declare +x __tl_n; shopt -s histappend; HISTCONTROL=\"ignorespace\${HISTCONTROL:+:\$HISTCONTROL}\"; PS1=; " +
            FUNCS + " PROMPT_COMMAND=__tl_mark; trap __tl_x EXIT;" + cd + "\n"
    }

 /**
 * Línea de arranque (usuario) o de la shell de root ([cwdB64] = null). Devuelve bytes con el
 * nonce dentro: quien la escribe la pone a cero.
 */
    fun init(nonce: Nonce, cwdB64: String?): ByteArray {
        require(cwdB64 == null || cwdB64.all { it.isLetterOrDigit() || it == '+' || it == '/' || it == '=' })
        val a = prefix().toByteArray(Charsets.US_ASCII)
        val n = nonce.bytes()
        val b = suffix(cwdB64).toByteArray(Charsets.UTF_8)
        val out = ByteArray(a.size + n.size + b.size)
        System.arraycopy(a, 0, out, 0, a.size)
        System.arraycopy(n, 0, out, a.size, n.size)
        System.arraycopy(b, 0, out, a.size + n.size, b.size)
        n.fill(0)
        return out
    }

 /** Consulta de TAB: la línea va solo en base64 entre comillas simples (nunca la línea tal cual). */
 /** Consulta de TAB nueva: [kind] `c` (orden) o `f` (ruta), [wordB64] = palabra literal en base64. Con espacio inicial (no entra en el historial). */
    fun keyQuery(kind: Char, wordB64: String): String {
        require(kind == 'c' || kind == 'f' || kind == 'l')
        require(wordB64.all { it.isLetterOrDigit() || it == '+' || it == '/' || it == '=' })
 // 'l': define __tl_l si falta (una vez por sesión de bash) y consulta; todo en una línea < 4096 bytes.
        if (kind == 'l') return " declare -F __tl_l >/dev/null || { $LINE_FUNC }; __tl_k l '$wordB64'\n"
        return " __tl_k $kind '$wordB64'\n"
    }

    fun completionQuery(lineB64: String): String {
        require(lineB64.all { it.isLetterOrDigit() || it == '+' || it == '/' || it == '=' })
        return " __tl_c '$lineB64'\n"
    }

 /**
 * orden FIJA de `linux passwd` (proot aparte `-0`, sin tty). `usuario:contraseña\n`
 * llega solo por stdin; nunca va en argv, entorno ni ficheros.
 */
    const val PASSWD_SCRIPT = "chpasswd -c SHA512"

 /** Parada limpia: `exit` oculto (empieza por espacio). */
    const val EXIT = " exit\n"

 // ------------------------------------------------------------- ficheros del rootfs

    fun hostnameFile(host: String) = "$host\n"

    fun hostsFile(host: String) =
        "127.0.0.1 localhost\n127.0.1.1 $host\n::1 localhost ip6-localhost ip6-loopback\n"

    const val BASHRC_BEGIN = "# >>> PenguinShell >>>"
    const val BASHRC_END = "# <<< PenguinShell <<<"
    const val BASHRC_BEGIN_LEGACY = "# >>> Terminal Launcher (beta.6) >>>"
    const val BASHRC_END_LEGACY = "# <<< Terminal Launcher (beta.6) <<<"

 /** Bloque de /etc/bash.bashrc: PS1 con el hostname fijo (no `\h`) y `#` para root, e historial. */
    fun bashrcBlock(host: String) = "$BASHRC_BEGIN\n" + MobilePackages.terminal +
 // el mismo formato que el prompt del launcher (core.PromptFormat), sin `\h`.
        "if [ -n \"\$PS1\" ]; then if [ \"\${EUID:-1}\" = 0 ]; then PS1='${PromptFormat.ps1(host, true)}'; else PS1='${PromptFormat.ps1(host, false)}'; fi; fi\n" +
        "shopt -s histappend\n" +
        "case \":\${HISTCONTROL-}:\" in *:ignorespace:*|*:ignoreboth:*) ;; *) HISTCONTROL=\"ignorespace\${HISTCONTROL:+:\$HISTCONTROL}\";; esac\n" +
        "$BASHRC_END\n"

 /** Sustituye (o añade) el bloque en el texto de /etc/bash.bashrc. */
    fun withBashrcBlock(text: String, host: String): String {
        val base = stripBashrcBlock(stripBashrcBlock(text, BASHRC_BEGIN, BASHRC_END), BASHRC_BEGIN_LEGACY, BASHRC_END_LEGACY)
        return base.trimEnd('\n') + (if (base.isEmpty()) "" else "\n") + bashrcBlock(host)
    }

 /** Quita un bloque delimitado (el actual o el legado de Terminal Launcher) para reescribirlo. */
    fun stripBashrcBlock(text: String, begin: String, end: String): String {
        val b = text.indexOf(begin)
        val e = text.indexOf(end)
        return if (b >= 0 && e > b) text.substring(0, b) + text.substring(e + end.length).trimStart('\n') else text
    }

 /** sudo sin pty propio: la shell de root queda en nuestro PTY (eco y marca coherentes). */
    const val SUDOERS_NAME = "90-tl-user"
 /** sudo con contraseña del usuario (root sigue bloqueado) y sin pty propio: la shell de root queda en nuestro PTY. */
    fun sudoers(user: String): String {
        require(LinuxUser.isValid(user))
        return "# PenguinShell: root shell on the launcher terminal (root inside proot only).\n" +
            "Defaults !use_pty\n$user ALL=(ALL:ALL) ALL\n"
    }

 // ------------------------------------------------------------- paquetes opcionales

    val EXTRAS = listOf("bash-completion", "procps", "libterm-readline-gnu-perl")

 /**
 * instalación de [EXTRAS] tras el «sí» del diálogo del launcher. Se ejecuta con
 * `/bin/sh -c` en un proot APARTE con root falso (-0, como la pasada de alta), sin PTY, con stdin
 * cerrado y sin sudo ni contraseña. Orden fija: ningún dato del usuario. DEBIAN_FRONTEND solo aquí.
 * Nunca se escribe en la shell del usuario ni entra en ningún historial.
 */
 /**
 * antes de instalar se reparan los paquetes a medias que dejó el proot ≤ en arm64:
 * `dpkg --configure -a` (puede fallar y se sigue), luego se reinstalan los que dpkg marca como
 * «reinst-required» (3.ª letra R de `db:Status-Abbrev`, p. ej. libzstd1 «iUR» tras «unable to securely
 * remove ...dpkg-tmp»), que `--fix-broken` no arregla, y por último `--fix-broken install`.
 * Orden fija y constante: ningún dato del usuario, sin sudo.
 */
    const val REINST_REQUIRED = "dpkg-query -W -f '\${db:Status-Abbrev} \${binary:Package}\\n' | awk 'substr(\$1,3,1)==\"R\"{print \$2}'"
    val EXTRAS_SCRIPT = "DEBIAN_FRONTEND=noninteractive dpkg --configure -a; " +
        "DEBIAN_FRONTEND=noninteractive apt-get update -q && " +
        "$REINST_REQUIRED | DEBIAN_FRONTEND=noninteractive xargs -r apt-get -y -q install --reinstall && " +
        "DEBIAN_FRONTEND=noninteractive apt-get -y -q --fix-broken install && " +
        "DEBIAN_FRONTEND=noninteractive apt-get install -y -q --no-install-recommends ${EXTRAS.joinToString(" ")}"
}
