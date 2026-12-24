package org.nivoshell.penguinshell.core

/**
 * F4: reglas puras (sin Android ni disco) de la copia de seguridad de Linux.
 * Las usa el motor de la FULL al exportar e importar; aquí solo se decide, no se escribe nada.
 *
 * Formato (un solo .tar.gz):
 * - `manifest.properties` (primera entrada, obligatoria): `format=1`, `distro=<id>`.
 * - `launcher/settings.bin`: ajustes del launcher (≤ [Limits.settingsBytes]).
 * - `rootfs/…`: el rootfs de la distro activa (incluye /home), sin shadow ni gshadow.
 */
object BackupRules {
    const val FORMAT = 1
    val SUPPORTED_FORMATS: Set<Int> = setOf(1)
    const val MANIFEST = "manifest.properties"
    const val SETTINGS = "launcher/settings.bin"
    const val LAUNCHER_DIR = "launcher"
    const val ROOTFS = "rootfs"

 /** Nunca salen del dispositivo: ni hashes de contraseñas ni sus copias. */
    val EXCLUDED: Set<String> = setOf("etc/shadow", "etc/shadow-", "etc/gshadow", "etc/gshadow-")

    data class Limits(
        val totalBytes: Long = 8L shl 30,        // 8 GiB descomprimidos (tar completo)
        val entryBytes: Long = 4L shl 30,        // 4 GiB por fichero
        val entries: Int = 500_000,
        val pathBytes: Int = 4096,
        val componentBytes: Int = 255,
        val settingsBytes: Int = 1 shl 20,       // 1 MiB
        val manifestBytes: Int = 4096,
        val metaBytes: Int = 64 * 1024,          // cabeceras pax / GNU largas
        val maxRatio: Long = 100,                // descomprimido / comprimido…
        val ratioAfterBytes: Long = 32L shl 20,  // …a partir de 32 MiB descomprimidos
    )

    class Violation(message: String) : java.io.IOException(message)

 // ------------------------------------------------------------------ rutas

 /**
 * Componentes de un nombre de entrada, o null si no vale: vacío, con NUL, absoluto, con `..`,
 * demasiado largo o con un componente de más de [Limits.componentBytes]. `.` y `//` se ignoran.
 */
    fun entryParts(name: String, limits: Limits = Limits()): List<String>? {
        if (name.isEmpty() || name.contains('\u0000') || name.startsWith("/")) return null
        if (name.toByteArray(Charsets.UTF_8).size > limits.pathBytes) return null
        val parts = name.split('/').filter { it.isNotEmpty() && it != "." }
        if (parts.isEmpty()) return null
        for (p in parts) {
            if (p == "..") return null
            if (p.toByteArray(Charsets.UTF_8).size > limits.componentBytes) return null
        }
        return parts
    }

 /** Ruta relativa al rootfs si [parts] cuelga de `rootfs/`; "" para la propia carpeta; null si no. */
    fun rootfsRel(parts: List<String>): String? =
        if (parts.firstOrNull() == ROOTFS) parts.drop(1).joinToString("/") else null

 /** true si [rel] (relativa al rootfs) no se exporta. */
    fun excludedFromExport(rel: String): Boolean = rel in EXCLUDED

 /** true si algún antecesor propio de [rel] es un symlink del archivo (no se escribe a través de él). */
    fun underSymlink(rel: String, links: Map<String, String>): Boolean {
        var i = rel.indexOf('/')
        while (i >= 0) {
            if (rel.substring(0, i) in links) return true
            i = rel.indexOf('/', i + 1)
        }
        return false
    }

 /**
 * true si el symlink [linkRel] → [target] sale del rootfs o no se puede resolver (bucle,
 * destino vacío o con NUL). Los destinos absolutos cuentan desde la raíz del rootfs. Se
 * resuelve componente a componente siguiendo los demás symlinks del archivo ([links]: ruta
 * relativa → destino), así que `a -> .` + `b -> a/..` también se detecta.
 */
    fun symlinkEscapes(linkRel: String, target: String, links: Map<String, String>, limits: Limits = Limits()): Boolean {
        if (target.isEmpty() || target.contains('\u0000')) return true
        if (target.toByteArray(Charsets.UTF_8).size > limits.pathBytes) return true
        val stack = ArrayList<String>()
        if (!target.startsWith("/")) stack.addAll(linkRel.split('/').filter { it.isNotEmpty() }.dropLast(1))
        val queue = ArrayDeque(target.split('/'))
        var hops = 0
        while (queue.isNotEmpty()) {
            val c = queue.removeFirst()
            when (c) {
                "", "." -> continue
 // Semántica del kernel con el rootfs como raíz: ".." en "/" se queda en "/".
                ".." -> { if (stack.isNotEmpty()) stack.removeAt(stack.size - 1); continue }
            }
            stack.add(c)
            val next = links[stack.joinToString("/")] ?: continue
            if (++hops > 40) return true
            if (next.isEmpty() || next.contains('\u0000')) return true
            stack.removeAt(stack.size - 1)
            if (next.startsWith("/")) stack.clear()
            val more = next.split('/')
            for (k in more.indices.reversed()) queue.addFirst(more[k])
        }
        return false
    }

 // ------------------------------------------------------------------ permisos

 /**
 * Modo final de una entrada: recortado a 07777; setuid/setgid solo en ficheros regulares del
 * rootfs con uid 0 en el archivo y sin escritura de grupo ni de otros. El dueño real será el
 * uid de la app (no hay chown).
 */
    fun sanitizeMode(mode: Long, regularFile: Boolean, uid: Long, inRootfs: Boolean = true): Int {
        var m = (mode and 0xFFF).toInt() // 07777
        val keepSpecial = regularFile && inRootfs && uid == 0L && (m and 0b000_010_010) == 0 // sin g+w ni o+w
        if (!keepSpecial) m = m and SETUID_SETGID.inv()
        return m
    }

    private const val SETUID_SETGID = 0xC00 // 06000

 // ------------------------------------------------------------------ manifest

 /** Distros que puede nombrar una copia. Solo se importan las que además se pueden montar (ver el motor). */
    val ALLOWED_DISTROS: Set<String> = setOf("debian") // solo Debian

    private val USER_NAME = Regex("[a-z_][a-z0-9_-]{0,31}")

 /** Nombre de usuario POSIX aceptable para el alta: formato `[a-z_][a-z0-9_-]{0,31}` y nunca `root`. */
    fun validUserName(name: String): Boolean = USER_NAME.matches(name) && name != "root"

 /** [user] = usuario Linux de la copia (opcional); se usa en el alta tras importar. */
    data class Manifest(val format: Int, val distro: String, val user: String? = null)

    fun formatManifest(m: Manifest): String =
        "format=${m.format}\ndistro=${m.distro}\n" + (m.user?.takeIf { validUserName(it) }?.let { "user=$it\n" } ?: "")

 /**
 * Lee y valida el manifest; lanza [Violation] si falta algo, la versión no está soportada, la
 * distro no está permitida o montable ([supportedDistros]) o el usuario no es válido.
 */
    fun parseManifest(bytes: ByteArray, supportedDistros: Set<String>): Manifest {
        val map = HashMap<String, String>()
        for (line in String(bytes, Charsets.UTF_8).lines()) {
            val l = line.trim()
            if (l.isEmpty() || l.startsWith("#")) continue
            val eq = l.indexOf('=')
            if (eq <= 0) throw Violation("el índice de la copia no es válido")
            map[l.substring(0, eq).trim()] = l.substring(eq + 1).trim()
        }
        val format = map["format"]?.toIntOrNull() ?: throw Violation("la copia no indica su versión")
        if (format !in SUPPORTED_FORMATS) throw Violation("formato de copia no compatible: $format")
        val distro = map["distro"] ?: throw Violation("la copia no indica la distribución")
        if (distro !in ALLOWED_DISTROS || distro !in supportedDistros) throw Violation("distribución no compatible: '$distro'")
        val user = map["user"]?.takeIf { it.isNotEmpty() }
        if (user != null && !validUserName(user)) throw Violation("el usuario de Linux de la copia no es válido")
        return Manifest(format, distro, user)
    }

 /** uid de [user] en un /etc/passwd, o null si no está (o el uid no es un número). */
    fun uidOf(passwd: String, user: String): Long? {
        for (line in passwd.lines()) {
            val f = line.split(':')
            if (f.size >= 3 && f[0] == user) return f[2].toLongOrNull()
        }
        return null
    }

 // ------------------------------------------------------------------ shadow tras importar

 /** Campo de contraseña bloqueada: nunca vacío, nunca una contraseña usable. */
    const val LOCKED = "!*"

 /**
 * /etc/shadow nuevo a partir de /etc/passwd: una línea por cuenta, todas bloqueadas con `!*`
 * (ninguna vacía). El alta pone luego la del usuario por stdin a chpasswd y bloquea root.
 */
    fun lockedShadow(passwd: String, epochDays: Long): String = buildString {
        for (line in passwd.lines()) {
            val name = line.substringBefore(':', "")
            if (name.isEmpty() || line.startsWith("#")) continue
            append(name).append(':').append(LOCKED).append(':').append(epochDays).append(":0:99999:7:::\n")
        }
    }

 /** /etc/gshadow nuevo a partir de /etc/group, sin contraseñas de grupo. */
    fun lockedGshadow(group: String): String = buildString {
        for (line in group.lines()) {
            val f = line.split(':')
            if (f.size < 3 || f[0].isEmpty() || line.startsWith("#")) continue
            append(f[0]).append(':').append(LOCKED).append("::").append(f.getOrElse(3) { "" }).append('\n')
        }
    }

 /**
 * /etc/passwd o /etc/group con el segundo campo a `x` en todas las líneas: así ninguna cuenta
 * queda con la contraseña vacía (o con un hash) en el propio fichero y todas pasan por shadow.
 */
    fun forceShadowField(text: String): String = text.lines().joinToString("\n") { line ->
        val f = line.split(':')
        if (line.startsWith("#") || f.size < 2 || f[0].isEmpty()) line
        else (listOf(f[0], "x") + f.drop(2)).joinToString(":")
    }
}
