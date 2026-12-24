// SPDX-License-Identifier: GPL-3.0-or-later
package org.nivoshell.penguinshell.sysadmin

/**
 * Un servidor guardado. Nunca lleva contraseñas ni claves: solo cómo llegar a él.
 * [name] es también el nombre con el que se usa en Debian (`ssh web`, `scp fichero web:`).
 */
data class Server(
    val name: String,
    val host: String,
    val user: String = "",
    val port: Int = 22,
    val group: String = "",
    /** Otro servidor guardado por el que hay que pasar (ProxyJump). */
    val jump: String = "",
    /** Clave concreta dentro de la carpeta personal de Debian. Vacío = las habituales de SSH. */
    val key: String = "",
    /** Puertos que se vigilan además del de SSH (web, base de datos…). */
    val watch: List<Int> = emptyList(),
    /** Dirección física para encenderlo por red (Wake-on-LAN). */
    val mac: String = "",
) {
    val address: String get() = (if (user.isEmpty()) "" else "$user@") +
        (if (':' in host) "[$host]" else host) + if (port == 22) "" else ":$port"
}

/** Reglas de cada campo. Lo que entra aquí acaba en un fichero de SSH, así que todo va por lista blanca. */
object ServerRules {
    const val MAX = 200
    private val NAME = Regex("[a-z0-9][a-z0-9._-]{0,31}")
    private val HOST = Regex("[A-Za-z0-9](?:[A-Za-z0-9._-]{0,251}[A-Za-z0-9])?")
    private val IPV6 = Regex("[0-9A-Fa-f:.]{2,45}(?:%[A-Za-z0-9._-]{1,16})?")
    private val USER = Regex("[A-Za-z0-9_][A-Za-z0-9._@-]{0,63}")
    private val KEY = Regex("(?:~/|/)[A-Za-z0-9._/-]{1,200}")
    private val MAC = Regex("[0-9A-F]{2}(?::[0-9A-F]{2}){5}")

    fun validHost(h: String): Boolean = when {
        ':' in h -> h.count { it == ':' } >= 2 && IPV6.matches(h)
        // «1.2.3.400» no es un nombre: con solo cifras y puntos tiene que ser una IPv4 de verdad.
        h.isNotEmpty() && h.all { it.isDigit() || it == '.' } -> ipv4(h)
        else -> HOST.matches(h) && ".." !in h
    }

    private fun ipv4(h: String): Boolean {
        val parts = h.split('.')
        return parts.size == 4 && parts.all { p -> p.length in 1..3 && p.toInt() <= 255 }
    }

    fun mac(text: String): String? = text.trim().uppercase().replace('-', ':').takeIf { MAC.matches(it) }

    /** «80, 443 8080» → puertos sin repetir, o null si alguno no vale. */
    fun ports(text: String, max: Int = 8): List<Int>? {
        val parts = text.split(',', ' ', ';').filter { it.isNotBlank() }
        val out = parts.map { it.trim().toIntOrNull()?.takeIf { p -> p in 1..65535 } ?: return null }.distinct()
        return out.takeIf { it.size <= max }
    }

    /** null = vale; si no, qué hay que corregir. [others]: el resto de servidores guardados. */
    fun problem(s: Server, others: List<Server>): String? = when {
        !NAME.matches(s.name) -> "El nombre usa minúsculas, números, puntos y guiones (máximo 32)."
        others.any { it.name == s.name } -> "Ya hay un servidor llamado ${s.name}."
        !validHost(s.host) -> "Escribe una dirección válida, como 192.168.1.10 o web.ejemplo.com."
        s.user.isNotEmpty() && !USER.matches(s.user) -> "El usuario tiene caracteres que no valen."
        s.port !in 1..65535 -> "El puerto va de 1 a 65535."
        s.group.length > 32 || s.group.any { it.isISOControl() } -> "El grupo es demasiado largo."
        s.key.isNotEmpty() && (!KEY.matches(s.key) || ".." in s.key) -> "La ruta de la clave no vale. Ejemplo: ~/.ssh/id_ed25519"
        s.watch.size > 8 || s.watch.any { it !in 1..65535 } -> "Como máximo 8 puertos, de 1 a 65535."
        s.mac.isNotEmpty() && !MAC.matches(s.mac) -> "La dirección física tiene la forma AA:BB:CC:DD:EE:FF."
        s.jump.isNotEmpty() -> jumpProblem(s, others)
        else -> null
    }

    private fun jumpProblem(s: Server, others: List<Server>): String? {
        val byName = others.associateBy { it.name } + (s.name to s)
        var next = s.jump
        repeat(byName.size + 1) {
            if (next.isEmpty()) return null
            if (next == s.name) return "El servidor de salto acaba volviendo a ${s.name}."
            next = (byName[next] ?: return "No hay ningún servidor llamado $next.").jump
        }
        return "Los servidores de salto forman un círculo."
    }
}

/** Lista de servidores y su forma en disco: una línea por servidor, campos separados por tabulador. */
data class ServerBook(val servers: List<Server> = emptyList()) {
    fun find(name: String): Server? = servers.firstOrNull { it.name == name.trim().lowercase() }

    /** Guarda [s] en lugar de [old] (null = nuevo). Devuelve el motivo si no se puede. */
    fun put(s: Server, old: String? = null): Pair<ServerBook, String?> {
        val rest = servers.filter { it.name != old }
        ServerRules.problem(s, rest)?.let { return this to it }
        if (old == null && servers.size >= ServerRules.MAX) return this to "Has llegado al máximo de ${ServerRules.MAX} servidores."
        // Al cambiar el nombre, quien saltaba por él lo sigue haciendo.
        val moved = servers.map { if (it.name == old) s else if (old != null && it.jump == old) it.copy(jump = s.name) else it }
        val list = if (old != null && servers.any { it.name == old }) moved else servers + s
        return ServerBook(list.sortedWith(ORDER)) to null
    }

    fun remove(name: String): Pair<ServerBook, String?> {
        servers.firstOrNull { it.jump == name }?.let { return this to "${it.name} pasa por $name. Cámbialo antes de borrar este." }
        return ServerBook(servers.filter { it.name != name }) to null
    }

    fun encode(): String = HEADER + "\n" + servers.joinToString("") { s ->
        listOf(s.name, s.host, s.user, s.port.toString(), s.group, s.jump, s.key, s.watch.joinToString(","), s.mac)
            .joinToString("\t") + "\n"
    }

    companion object {
        const val HEADER = "penguinshell-servidores 1"
        private val ORDER = compareBy<Server>({ it.group.isEmpty() }, { it.group.lowercase() }, { it.name })

        /** null = el fichero no se entiende (no se debe sobrescribir). Las líneas que no valen se saltan. */
        fun decode(text: String): ServerBook? {
            val lines = text.lines()
            if (lines.firstOrNull() != HEADER) return null
            val parsed = lines.drop(1).take(ServerRules.MAX).mapNotNull { line ->
                val f = line.split('\t')
                if (f.size < 9) null else Server(f[0], f[1], f[2], f[3].toIntOrNull() ?: 0, f[4], f[5], f[6],
                    ServerRules.ports(f[7]) ?: emptyList(), f[8])
            }
            // Los saltos se comprueban con la lista completa: el orden de las líneas da igual.
            val unique = parsed.distinctBy { it.name }
            return ServerBook(unique.filter { s -> ServerRules.problem(s, unique.filter { it !== s }) == null }.sortedWith(ORDER))
        }
    }
}

/** Fichero que leen `ssh`, `scp`, `sftp` y `rsync` en Debian. Se incluye desde `~/.ssh/config`. */
object SshConfig {
    const val FILE = "penguinshell.conf"
    const val BEGIN = "# >>> PenguinShell >>>"
    const val END = "# <<< PenguinShell <<<"

    fun render(book: ServerBook): String = buildString {
        append("# Lo escribe Penguin Shell con tus servidores guardados. Tus cambios van en el fichero config.\n")
        for (s in book.servers) {
            append("\nHost ${s.name}\n    HostName ${s.host}\n    Port ${s.port}\n")
            if (s.user.isNotEmpty()) append("    User ${s.user}\n")
            if (s.jump.isNotEmpty()) append("    ProxyJump ${s.jump}\n")
            if (s.key.isNotEmpty()) append("    IdentityFile ${s.key}\n")
            append("    ConnectTimeout 12\n    ServerAliveInterval 30\n    ServerAliveCountMax 4\n")
        }
    }

    /** Añade la inclusión al principio de [config] (antes de cualquier `Host`). null = ya estaba. */
    fun withInclude(config: String): String? =
        if (BEGIN in config) null else "$BEGIN\nInclude $FILE\n$END\n" + (if (config.isEmpty()) "" else "\n$config")
}
