// SPDX-License-Identifier: GPL-3.0-or-later
package org.nivoshell.penguinshell.sysadmin

/** Lo que se puede hacer con un servidor guardado. Cada acción abre su propia pestaña de Debian. */
enum class ServerAction(val verb: String, val label: String) {
    CONNECT("conectar", "Conectar"),
    SUMMARY("resumen", "Resumen"),
    LOGS("registros", "Registros"),
    FILES("archivos", "Archivos"),
    KEY("clave", "Instalar clave"),
    RUN("ejecutar", "Ejecutar");

    companion object {
        fun of(verb: String): ServerAction? = entries.firstOrNull { it.verb == verb.lowercase() }
    }
}

/**
 * Órdenes de `sh` que se ejecutan en la pestaña. El nombre del servidor ya pasó por [ServerRules]
 * y aun así va entre comillas; lo que escribe el usuario viaja como un único argumento.
 */
object ServerScripts {
    fun quote(s: String): String = "'" + s.replace("'", "'\\''") + "'"

    /** Si falta el cliente de SSH, ofrece instalarlo una vez con apt. */
    private val NEED_SSH = """
        need_ssh() {
          command -v ssh >/dev/null 2>&1 && return 0
          printf 'Falta el cliente de SSH en Debian. ¿Lo instalo ahora? [S/n] '
          read -r r || return 1
          case "${'$'}r" in [nN]*) return 1;; esac
          echo 'Escribe la contraseña de tu usuario de Debian si te la pide.'
          sudo sh -c 'apt-get update && DEBIAN_FRONTEND=noninteractive apt-get install -y --no-install-recommends openssh-client'
          command -v ssh >/dev/null 2>&1
        }
    """.trimIndent()

    /** Resumen de solo lectura. Usa lo que haya en el servidor y se salta lo que falte. */
    val SUMMARY = """
        t() { printf '\n\033[1m%s\033[0m\n' "${'$'}1"; }
        has() { command -v "${'$'}1" >/dev/null 2>&1; }
        export LC_ALL=C
        t Sistema
        ( . /etc/os-release 2>/dev/null; echo "${'$'}(uname -n) · ${'$'}{PRETTY_NAME:-${'$'}(uname -s)} · ${'$'}(uname -r)" )
        uptime
        t Memoria
        if has free; then free -h; else head -n 3 /proc/meminfo 2>/dev/null; fi
        t Disco
        df -hP -x tmpfs -x devtmpfs -x squashfs -x overlay 2>/dev/null || df -hP
        t 'Procesos con más CPU'
        ps -eo pid,user,pcpu,pmem,comm --sort=-pcpu 2>/dev/null | head -n 6
        if has systemctl; then
          t 'Servicios con fallos'
          f=${'$'}(systemctl --failed --no-legend --plain 2>/dev/null)
          if [ -n "${'$'}f" ]; then printf '\033[31m%s\033[0m\n' "${'$'}f"; else echo Ninguno; fi
        fi
        if has ss; then t 'Puertos que escuchan'; ss -tlnH 2>/dev/null | awk '{print ${'$'}4}' | sed 's/.*://' | sort -nu | tr '\n' ' '; echo; fi
        if has apt-get; then
          t 'Actualizaciones pendientes'
          apt-get -s -o Debug::NoLocking=true upgrade 2>/dev/null | awk '/^Inst/{n++} END{print n+0}'
        fi
        [ -f /var/run/reboot-required ] && printf '\n\033[33mNecesita reiniciarse.\033[0m\n'
        if has who; then t 'Sesiones abiertas'; who; fi
        exit 0
    """.trimIndent()

    private const val LOGS = "if command -v journalctl >/dev/null 2>&1; then exec journalctl -n 100 -f; fi; " +
        "for f in /var/log/syslog /var/log/messages; do [ -r \"\$f\" ] && exec tail -n 100 -F \"\$f\"; done; " +
        "echo 'No hay registros que pueda leer este usuario.'; exit 1"

    private const val MAKE_KEY = "mkdir -p ~/.ssh && chmod 700 ~/.ssh; " +
        "k=; for f in ~/.ssh/id_ed25519 ~/.ssh/id_ecdsa ~/.ssh/id_rsa; do [ -f \"\$f.pub\" ] && k=\"\$f\" && break; done; " +
        "if [ -z \"\$k\" ]; then k=~/.ssh/id_ed25519; " +
        "echo 'Voy a crear tu clave. Elige una contraseña para protegerla: sin ella, nadie podrá usarla aunque copie el fichero.'; " +
        "ssh-keygen -q -t ed25519 -a 64 -C penguinshell -f \"\$k\" || exit 1; fi; "

    /** Orden que se ejecuta para [action]. [command] solo se usa con [ServerAction.RUN]. */
    private fun body(server: Server, action: ServerAction, command: String): String {
        val n = quote(server.name)
        return when (action) {
            ServerAction.CONNECT -> "ssh $n"
            ServerAction.SUMMARY -> "ssh -T $n ${quote("sh -c " + quote(SUMMARY))}"
            ServerAction.LOGS -> "echo 'Ctrl+C para terminar.'; ssh -t $n ${quote("sh -c " + quote(LOGS))}"
            ServerAction.FILES -> "echo 'Órdenes: ls, cd, get fichero, put fichero, exit.'; sftp $n"
            ServerAction.KEY -> if (server.key.isEmpty())
                "( $MAKE_KEY ssh-copy-id -i \"\$k.pub\" $n )"
            else "ssh-copy-id -i ${path(server.key)}.pub $n"
            ServerAction.RUN -> "ssh -t $n ${quote(command)}"
        }
    }

    /** `~/` lo tiene que ampliar la shell: queda fuera de las comillas. */
    private fun path(p: String) = if (p.startsWith("~/")) "~/" + quote(p.drop(2)) else quote(p)

    /** Pestaña con `red …`: la consulta la hacen los programas de Debian y se puede repetir a mano. */
    fun net(args: List<String>): String {
        val line = (listOf("red") + args).joinToString(" ") { if (Regex("[A-Za-z0-9._:/,@%-]+").matches(it)) it else quote(it) }
        return "$line\nprintf '\\n\\033[2mPara repetir: %s   Para cerrar la pestaña: exit\\033[0m\\n' ${quote(line)}\nexec /bin/bash -l"
    }

    fun title(server: Server, action: ServerAction): String =
        if (action == ServerAction.CONNECT) server.name else "${server.name} · ${action.label.lowercase()}"

    /**
     * Guion completo de la pestaña. Al terminar deja una terminal de Debian normal, para que un
     * error de conexión se pueda leer y repetir en lugar de cerrar la pestaña de golpe.
     */
    fun tab(server: Server, action: ServerAction, command: String = ""): String {
        val say = quote("${action.label}: ${server.address}")
        return "$NEED_SSH\n" +
            "printf '\\033[2m%s\\033[0m\\n' $say\n" +
            "if need_ssh; then\n${body(server, action, command)}\nc=${'$'}?\n" +
            "if [ ${'$'}c -eq 255 ]; then printf '\\n\\033[31mNo se pudo conectar con %s.\\033[0m\\n' ${quote(server.name)}\n" +
            "elif [ ${'$'}c -ne 0 ]; then printf '\\n\\033[33mHa terminado con el código %s.\\033[0m\\n' \"${'$'}c\"; fi\n" +
            "else echo 'Sin el cliente de SSH no se puede conectar.'; fi\n" +
            "printf '\\033[2mPara repetir: %s   Para cerrar la pestaña: exit\\033[0m\\n' ${quote("ssh " + server.name)}\n" +
            "exec /bin/bash -l"
    }
}
