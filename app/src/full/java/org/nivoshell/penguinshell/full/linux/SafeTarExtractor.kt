package org.nivoshell.penguinshell.full.linux

import org.nivoshell.penguinshell.core.BackupRules
import org.nivoshell.penguinshell.core.BackupRules.Violation
import java.io.FilterInputStream
import java.io.IOException
import java.io.InputStream
import java.nio.file.Files
import java.nio.file.LinkOption
import java.nio.file.Path
import java.nio.file.Paths
import java.nio.file.StandardOpenOption
import java.nio.file.attribute.FileTime
import java.util.concurrent.TimeUnit
import java.util.zip.GZIPInputStream

/**
 * Extractor de .tar.gz con las reglas de [BackupRules], para copias de seguridad y para los rootfs
 * descargados (F3). Escribe solo dentro de [extract]`.newRoot` (que debe estar vacío):
 *  - rutas absolutas, `..`, vacías o con NUL, y rutas/componentes demasiado largos: error;
 *  - los symlinks se crean al final, tras comprobar que su destino resuelto no sale del rootfs
 *    (los absolutos cuentan desde su raíz), así que nunca se escribe a través de uno;
 *  - hardlinks solo a ficheros ya extraídos dentro del rootfs (se copian: link() está prohibido);
 *  - setuid/setgid según [BackupRules.sanitizeMode];
 *  - límites de tamaño total, por entrada, número de entradas y ratio de compresión.
 * Diferencias por modo: en una copia ([backup] = true) dispositivos y FIFOs son error y se exigen
 * manifest y ajustes; en un rootfs oficial se ignoran (proot monta /dev) y los nombres van sin prefijo.
 */
class SafeTarExtractor(
    private val limits: BackupRules.Limits = BackupRules.Limits(),
    private val modes: FileModes = NioFileModes,
    private val supportedDistros: Set<String> = BackupEngine.DEFAULT_SUPPORTED,
) {
    @Volatile var cancelled = false

    companion object {
        const val WH = ".wh."
        const val OPAQUE = ".wh..wh..opq"
    }

    class Result(val manifest: BackupRules.Manifest?, val settings: ByteArray?, val setupUser: String?, val skipped: Int)

    /** Una capa OCI: tar (con [gzip] o sin comprimir) ya verificada por su digest. */
    class Layer(val gzip: Boolean, val open: () -> InputStream)

    private class DirMode(val path: Path, val mode: Int, val mtime: Long)

    private class State(val newRoot: Path, val rootReal: Path) {
        var manifest: BackupRules.Manifest? = null
        var settings: ByteArray? = null
        val links = LinkedHashMap<String, String>()
        val dirModes = ArrayList<DirMode>()
        var written = 0L
        var skipped = 0
        var entries = 0
        /** Rutas de la capa en curso: los whiteouts solo borran lo de capas anteriores. */
        val layer = HashSet<String>()
    }

    private fun begin(newRoot: Path): State {
        Files.createDirectories(newRoot)
        return State(newRoot, newRoot.toRealPath())
    }

    fun extract(input: InputStream, newRoot: Path, backup: Boolean): Result {
        val st = begin(newRoot)
        read(input, true, st, backup, layered = false)
        return finish(st, backup)
    }

    /**
     * Capas OCI en orden sobre [newRoot] (vacío), con whiteouts: `.wh.<nombre>` borra esa entrada de
     * las capas anteriores y `.wh..wh..opq` vacía la carpeta. Los symlinks de todas las capas se
     * crean al final, así que ningún borrado ni escritura pasa por uno.
     */
    fun extractLayers(layers: List<Layer>, newRoot: Path): Result {
        val st = begin(newRoot)
        for (l in layers) {
            st.layer.clear()
            l.open().use { read(it, l.gzip, st, backup = false, layered = true) }
        }
        return finish(st, backup = false)
    }

    private fun read(input: InputStream, gzip: Boolean, st: State, backup: Boolean, layered: Boolean) {
        // El llamante conserva la propiedad del flujo. El inflater se libera incluso al cancelar.
        val raw = Counting(object : FilterInputStream(input) {
            override fun close() = Unit
        })
        val tarStream = Counting(if (gzip) GZIPInputStream(raw, 64 * 1024) else raw) { tarBytes ->
            if (cancelled) throw IOException("cancelado")
            if (tarBytes > limits.totalBytes) throw Violation(if (backup) "la copia es demasiado grande" else "el archivo es demasiado grande")
            if (gzip && tarBytes > limits.ratioAfterBytes && tarBytes > raw.count * limits.maxRatio) throw Violation("compresión sospechosa")
        }
        tarStream.use { readEntries(it, st, backup, layered) }
    }

    private fun readEntries(tarStream: InputStream, st: State, backup: Boolean, layered: Boolean) {
        val newRoot = st.newRoot
        val rootReal = st.rootReal
        val links = st.links
        val r = BackupEngine.TarReader(tarStream, limits)

        while (true) {
            if (cancelled) throw IOException("cancelado")
            val e = r.next() ?: break
            if (++st.entries > limits.entries) throw Violation("demasiadas entradas en el archivo")
            if (backup && st.manifest == null) {
                if (e.name != BackupRules.MANIFEST || !e.isRegular) throw Violation("no es una copia de PenguinShell (falta el índice)")
                if (e.size > limits.manifestBytes) throw Violation("el índice de la copia es demasiado grande")
                st.manifest = BackupRules.parseManifest(r.readBytes(e.size), supportedDistros)
                continue
            }
            when (e.type) {
                '3', '4', '6' -> {
                    if (backup) throw Violation(if (e.type == '6') "la copia contiene una tubería con nombre" else "la copia contiene un fichero de dispositivo")
                    st.skipped++; r.skipRest(); continue
                }
                '0', '\u0000', '7', '5', '2', '1' -> {}
                else -> throw Violation("tipo de entrada no compatible en el archivo")
            }
            if (!backup && e.type == '5' && e.name.split('/').all { it.isEmpty() || it == "." }) { r.skipRest(); continue } // «./»
            val parts = BackupRules.entryParts(e.name, limits) ?: throw Violation("ruta no segura en el archivo")
            val rel: String
            if (backup) {
                val joined = parts.joinToString("/")
                if (joined == BackupRules.MANIFEST) throw Violation("el índice de la copia está repetido")
                if (joined == BackupRules.LAUNCHER_DIR && e.type == '5') { r.skipRest(); continue }
                if (joined == BackupRules.SETTINGS && e.isRegular) {
                    if (st.settings != null) throw Violation("los ajustes del launcher están repetidos")
                    if (e.size > limits.settingsBytes) throw Violation("los ajustes del launcher ocupan demasiado")
                    st.settings = r.readBytes(e.size); continue
                }
                rel = BackupRules.rootfsRel(parts) ?: throw Violation("entrada inesperada en la copia")
                if (rel.isEmpty()) {
                    if (e.type != '5') throw Violation("entrada incorrecta del sistema de ficheros")
                    st.dirModes.add(DirMode(newRoot, BackupRules.sanitizeMode(e.mode, false, e.uid), e.mtime)); r.skipRest(); continue
                }
            } else {
                rel = parts.joinToString("/")
            }
            if (layered && parts.last().startsWith(WH)) { whiteout(st, parts); r.skipRest(); continue }
            if (rel in links) {
                if (!layered) throw Violation("enlace repetido en el archivo")
                links.remove(rel) // una capa superior sustituye el enlace
            }
            if (BackupRules.underSymlink(rel, links)) throw Violation("entrada dentro de un enlace en el archivo")
            if (backup && BackupRules.excludedFromExport(rel)) { r.skipRest(); continue } // se regenera abajo
            val target = newRoot.resolve(rel).normalize()
            if (!target.startsWith(newRoot) || target == newRoot) throw Violation("ruta no segura en el archivo")
            Files.createDirectories(target.parent)
            if (!target.parent.toRealPath().startsWith(rootReal)) throw Violation("ruta no segura en el archivo")
            if (layered) st.layer.add(rel)

            when (e.type) {
                '5' -> {
                    if (!backup && Files.exists(target, LinkOption.NOFOLLOW_LINKS) &&
                        !Files.isDirectory(target, LinkOption.NOFOLLOW_LINKS)) Files.delete(target)
                    Files.createDirectories(target)
                    st.dirModes.add(DirMode(target, BackupRules.sanitizeMode(e.mode, false, e.uid), e.mtime))
                    r.skipRest()
                }
                '2' -> {
                    if (e.link.isEmpty() || e.link.contains('\u0000') || e.link.toByteArray().size > limits.pathBytes) throw Violation("enlace incorrecto en el archivo")
                    if (Files.exists(target, LinkOption.NOFOLLOW_LINKS)) {
                        if (!layered) throw Violation("un enlace pisa otra entrada del archivo")
                        removeRel(st, rel) // en disco aún no hay symlinks: el borrado no sale del rootfs
                    }
                    links[rel] = e.link
                    r.skipRest()
                }
                '1' -> {
                    val lp = BackupRules.entryParts(e.link, limits) ?: throw Violation("enlace duro fuera del sistema de ficheros")
                    val lrel = (if (backup) BackupRules.rootfsRel(lp) else lp.joinToString("/"))?.takeIf { it.isNotEmpty() }
                        ?: throw Violation("enlace duro fuera del sistema de ficheros")
                    if (lrel in links || BackupRules.underSymlink(lrel, links)) throw Violation("enlace duro fuera del sistema de ficheros")
                    val src = newRoot.resolve(lrel).normalize()
                    if (!src.startsWith(newRoot) || src == target) throw Violation("enlace duro incorrecto en el archivo")
                    if (!Files.isRegularFile(src, LinkOption.NOFOLLOW_LINKS)) throw Violation("falta el destino de un enlace duro en el archivo")
                    st.written += Files.size(src)
                    if (st.written > limits.totalBytes) throw Violation(if (backup) "la copia es demasiado grande" else "el archivo es demasiado grande")
                    if (!backup) deleteRegular(target)
                    Files.copy(src, target, LinkOption.NOFOLLOW_LINKS)
                    setMode(target, modes.get(src) or 256)
                    r.skipRest()
                }
                else -> { // fichero regular
                    if (e.size > limits.entryBytes) throw Violation("fichero demasiado grande en el archivo")
                    st.written += e.size
                    if (st.written > limits.totalBytes) throw Violation(if (backup) "la copia es demasiado grande" else "el archivo es demasiado grande")
                    // El temporal de una copia empieza vacío. CREATE_NEW detecta las entradas
                    // repetidas y evita comprobar y borrar cada fichero antes de escribirlo.
                    if (!backup) deleteRegular(target)
                    Files.newOutputStream(target, StandardOpenOption.CREATE_NEW, StandardOpenOption.WRITE, LinkOption.NOFOLLOW_LINKS)
                        .use { r.copyTo(it, e.size) }
                    setMode(target, BackupRules.sanitizeMode(e.mode, true, e.uid) or 256) // el dueño siempre puede leer
                    runCatching { Files.setLastModifiedTime(target, FileTime.from(e.mtime, TimeUnit.SECONDS)) }
                }
            }
        }
        r.drain(backup)
    }

    private fun finish(st: State, backup: Boolean): Result {
        val newRoot = st.newRoot
        val links = st.links
        val manifest = st.manifest
        if (backup) {
            if (manifest == null) throw Violation("no es una copia de PenguinShell (falta el índice)")
            if (st.settings == null) throw Violation("la copia no lleva los ajustes del launcher")
        }

        // Antes de crear ningún symlink: sin enlaces en disco, estas comprobaciones no pueden salir del temporal.
        if (backup) for (ex in BackupRules.EXCLUDED) links.remove(ex)
        for ((rel, t) in links) {
            checkCopyActive()
            if (BackupRules.symlinkEscapes(rel, t, links, limits)) throw Violation("un enlace apunta fuera del sistema de ficheros")
        }
        val hasShell = listOf("usr/bin/bash", "bin/bash").any { rel ->
            rel !in links && !BackupRules.underSymlink(rel, links) && Files.isRegularFile(newRoot.resolve(rel), LinkOption.NOFOLLOW_LINKS)
        }
        if (!hasShell) throw Violation("el sistema de ficheros no tiene bash")
        var setupUser: String? = null
        if (backup) {
            val passwd = lockAccounts(newRoot, links)
            val user = manifest!!.user
            if (user != null) {
                when (BackupRules.uidOf(passwd, user)) {
                    0L -> throw Violation("el usuario de Linux de la copia no es válido (uid 0)")
                    null -> {} // no está en el /etc/passwd de la copia: se ignora y el alta usa el usuario del launcher
                    else -> setupUser = user.takeIf { LinuxUser.isValid(it) }
                }
            }
        }

        for ((rel, t) in links) {
            checkCopyActive()
            val p = newRoot.resolve(rel)
            Files.createDirectories(p.parent)
            if (!p.parent.toRealPath().startsWith(st.rootReal)) throw Violation("ruta no segura en el archivo")
            Files.createSymbolicLink(p, Paths.get(t))
        }
        // Crear un enlace modifica la fecha de su carpeta. Reponerla solo al final.
        for (d in st.dirModes.sortedByDescending { it.path.nameCount }) {
            checkCopyActive()
            if (!Files.isDirectory(d.path, LinkOption.NOFOLLOW_LINKS)) continue // borrada por un whiteout
            setMode(d.path, d.mode or 448) // el dueño necesita rwx para seguir usándola y borrarla
            runCatching { Files.setLastModifiedTime(d.path, FileTime.from(d.mtime, TimeUnit.SECONDS)) }
        }
        return Result(manifest, st.settings, setupUser, st.skipped)
    }

    /** `.wh.<nombre>` o `.wh..wh..opq` (OCI image-spec, layer.md). Nunca toca nada fuera del rootfs. */
    private fun whiteout(st: State, parts: List<String>) {
        val dir = parts.dropLast(1).joinToString("/")
        if (dir.isNotEmpty() && (dir in st.links || BackupRules.underSymlink(dir, st.links))) throw Violation("marca de borrado dentro de un enlace en el archivo")
        val name = parts.last()
        if (name == OPAQUE) { opaque(st, dir); return }
        val victim = name.removePrefix(WH)
        if (victim.isEmpty() || victim == "." || victim == ".." || victim.startsWith(WH)) throw Violation("marca de borrado incorrecta en el archivo")
        val rel = if (dir.isEmpty()) victim else "$dir/$victim"
        if (rel !in st.layer) removeRel(st, rel)
    }

    /** Vacía [dir] de lo que venga de capas anteriores; lo de la capa en curso se queda. */
    private fun opaque(st: State, dir: String) {
        val p = if (dir.isEmpty()) st.newRoot else safe(st, dir)
        val names = HashSet<String>()
        if (Files.isDirectory(p, LinkOption.NOFOLLOW_LINKS)) Files.list(p).use { s -> s.forEach { names.add(it.fileName.toString()) } }
        val prefix = if (dir.isEmpty()) "" else "$dir/"
        for (k in st.links.keys) if (k.startsWith(prefix) && k.indexOf('/', prefix.length) < 0) names.add(k.substring(prefix.length))
        for (n in names) {
            val rel = prefix + n
            if (rel !in st.layer) removeRel(st, rel)
            else if (rel !in st.links && Files.isDirectory(safe(st, rel), LinkOption.NOFOLLOW_LINKS)) opaque(st, rel)
        }
    }

    private fun removeRel(st: State, rel: String) {
        st.links.keys.removeIf { it == rel || it.startsWith("$rel/") }
        val p = safe(st, rel)
        st.dirModes.removeIf { it.path.startsWith(p) }
        FileTree.deleteRecursively(p.toFile())
    }

    private fun safe(st: State, rel: String): Path {
        val p = st.newRoot.resolve(rel).normalize()
        if (!p.startsWith(st.newRoot) || p == st.newRoot) throw Violation("ruta no segura en el archivo")
        if (Files.exists(p.parent, LinkOption.NOFOLLOW_LINKS) && !p.parent.toRealPath().startsWith(st.rootReal)) throw Violation("ruta no segura en el archivo")
        return p
    }

    /**
     * Tras importar: passwd y group con `x` en el segundo campo (ninguna contraseña vacía ni hash en
     * ellos) y shadow/gshadow nuevos con todas las cuentas bloqueadas (`!*`). Devuelve el passwd.
     */
    private fun lockAccounts(root: Path, links: Map<String, String>): String {
        if ("etc" in links) return ""
        val etc = root.resolve("etc")
        if (!Files.isDirectory(etc, LinkOption.NOFOLLOW_LINKS)) return ""
        fun text(name: String): String {
            if ("etc/$name" in links) return ""
            val f = etc.resolve(name)
            if (!Files.isRegularFile(f, LinkOption.NOFOLLOW_LINKS) || Files.size(f) > 4L shl 20) return ""
            return String(Files.readAllBytes(f), Charsets.UTF_8)
        }
        fun write(name: String, content: String, mode: Int) {
            val f = etc.resolve(name)
            deleteRegular(f)
            Files.write(f, content.toByteArray(), StandardOpenOption.CREATE_NEW, StandardOpenOption.WRITE, LinkOption.NOFOLLOW_LINKS)
            setMode(f, mode)
        }
        val passwd = BackupRules.forceShadowField(text("passwd"))
        val group = BackupRules.forceShadowField(text("group"))
        if ("etc/passwd" !in links && passwd.isNotEmpty()) write("passwd", passwd, 420)
        if ("etc/group" !in links && group.isNotEmpty()) write("group", group, 420)
        val days = System.currentTimeMillis() / 86_400_000L
        write("shadow", BackupRules.lockedShadow(passwd, days), 416)
        write("gshadow", BackupRules.lockedGshadow(group), 416)
        return passwd
    }

    private fun setMode(p: Path, mode: Int) {
        try { modes.set(p, mode) } catch (e: Exception) {
            // Algunos sistemas de archivos no admiten bits especiales. Si tampoco se
            // pueden aplicar los permisos básicos, no publicar el rootfs incompleto.
            if (mode and 511 == mode) throw e
            modes.set(p, mode and 511)
        }
    }

    private fun deleteRegular(p: Path) {
        if (Files.isDirectory(p, LinkOption.NOFOLLOW_LINKS)) throw Violation("un fichero pisa una carpeta en el archivo")
        Files.deleteIfExists(p)
    }
}

/** Cuenta bytes leídos y avisa a [check] (límites, cancelación). */
internal class Counting(input: InputStream, private val check: ((Long) -> Unit)? = null) : FilterInputStream(input) {
    var count = 0L
    override fun read(): Int = super.read().also { if (it >= 0) add(1) }
    override fun read(b: ByteArray, off: Int, len: Int): Int = super.read(b, off, len).also {
        if (it == 0 && len > 0) throw IOException("la lectura del archivo se ha quedado parada")
        if (it > 0) add(it.toLong())
    }
    override fun skip(n: Long): Long {
        val k = read(ByteArray(minOf(n, 8192L).toInt().coerceAtLeast(0)))
        return if (k < 0) 0 else k.toLong()
    }
    private fun add(n: Long) { count += n; check?.invoke(count) }
}
