// SPDX-License-Identifier: GPL-3.0-or-later
package org.nivoshell.penguinshell.sysadmin

/** Una orden guardada con un título. Nunca se ejecuta sola: se escribe en la línea o se manda a un servidor. */
data class Snippet(val title: String, val command: String)

data class SnippetBook(val mine: List<Snippet> = emptyList()) {
    fun put(s: Snippet, old: Snippet? = null): Pair<SnippetBook, String?> {
        val clean = Snippet(s.title.trim(), s.command.trim())
        val rest = mine.filter { it != old }
        problem(clean, rest)?.let { return this to it }
        val at = mine.indexOf(old)
        return SnippetBook(if (at >= 0) mine.map { if (it == old) clean else it } else mine + clean) to null
    }

    fun remove(s: Snippet) = SnippetBook(mine - s)

    fun encode(): String = HEADER + "\n" + mine.joinToString("") { "${it.title}\t${it.command}\n" }

    companion object {
        const val HEADER = "penguinshell-ordenes 1"
        const val MAX = 200
        const val MAX_COMMAND = 1000

        private fun problem(s: Snippet, rest: List<Snippet>): String? = when {
            s.title.isEmpty() || s.title.length > 60 -> "Pon un título de hasta 60 caracteres."
            s.command.isEmpty() || s.command.length > MAX_COMMAND -> "Escribe la orden (hasta $MAX_COMMAND caracteres)."
            (s.title + s.command).any { it.isISOControl() } -> "La orden tiene que ir en una sola línea."
            rest.any { it.title == s.title } -> "Ya tienes una orden con ese título."
            rest.size >= MAX -> "Has llegado al máximo de $MAX órdenes."
            else -> null
        }

        fun decode(text: String): SnippetBook? {
            val lines = text.lines()
            if (lines.firstOrNull() != HEADER) return null
            var book = SnippetBook()
            for (line in lines.drop(1)) {
                val cut = line.indexOf('\t')
                if (cut > 0) book = book.put(Snippet(line.substring(0, cut), line.substring(cut + 1))).first
            }
            return book
        }

        /** Órdenes incluidas. Solo consultan: ninguna cambia nada en el servidor. */
        val INCLUDED: List<Pair<String, List<Snippet>>> = listOf(
            "Sistema" to listOf(
                Snippet("Espacio en disco", "df -h"),
                Snippet("Carpetas que más ocupan", "du -xh --max-depth=2 /var /home /opt 2>/dev/null | sort -rh | head -n 20"),
                Snippet("Memoria", "free -h"),
                Snippet("Procesos con más CPU", "ps aux --sort=-%cpu | head -n 15"),
                Snippet("Procesos con más memoria", "ps aux --sort=-%mem | head -n 15"),
            ),
            "Servicios" to listOf(
                Snippet("Servicios con fallos", "systemctl --failed"),
                Snippet("Errores desde el arranque", "journalctl -p err -b --no-pager | tail -n 50"),
                Snippet("Tareas programadas", "systemctl list-timers --no-pager; crontab -l"),
                Snippet("Contenedores Docker", "docker ps --format 'table {{.Names}}\\t{{.Status}}\\t{{.Ports}}'"),
            ),
            "Red" to listOf(
                Snippet("Puertos que escuchan", "ss -tulpn"),
                Snippet("Direcciones de red", "ip -br address"),
                Snippet("Conexiones abiertas", "ss -tn state established"),
            ),
            "Seguridad" to listOf(
                Snippet("Últimos accesos", "last -n 20"),
                Snippet("Accesos fallidos", "journalctl -t sshd --no-pager | grep -i failed | tail -n 30"),
                Snippet("Actualizaciones pendientes", "apt list --upgradable 2>/dev/null"),
            ),
        )
    }
}
