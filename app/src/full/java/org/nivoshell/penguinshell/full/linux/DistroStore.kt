package org.nivoshell.penguinshell.full.linux

import java.io.File
import java.nio.file.Files
import java.nio.file.LinkOption
import java.nio.file.StandardCopyOption

/**
 * F3: disposición en disco de las distros.
 *
 * filesDir/linux/ 0700; `net-off` y `active` (id de la distro activa); el log va a noBackupFilesDir/linux/last-start.log
 * filesDir/linux/distros/<id>/ `rootfs/`, `installed`, `user` (alta hecha), `setup-user` (alta pendiente)
 *
 * Una distro activa por sesión: se cambia con [setActive] solo sin sesión ni instalación en marcha.
 */
class DistroStore(val linuxDir: File) {
    val distrosDir = File(linuxDir, "distros")
    private val activeFile = File(linuxDir, "active")

    fun dir(id: String) = File(distrosDir, id)
    fun rootfs(id: String) = File(dir(id), "rootfs")
    fun marker(id: String) = File(dir(id), MARKER)
    fun isInstalled(id: String) = marker(id).isFile && Files.isDirectory(rootfs(id).toPath(), LinkOption.NOFOLLOW_LINKS)

 /** carpetas de Ubuntu/Fedora de versiones anteriores (solo se informan; nunca se arrancan). */
    fun legacyInstalled(): List<String> = RootfsSpec.LEGACY.filterKeys { dir(it).exists() }.values.toList()

 /** borra solo esas carpetas antiguas. Debian (y el resto de linux/) no se toca. */
    fun removeLegacy(): List<String> {
        val gone = mutableListOf<String>()
        for ((id, name) in RootfsSpec.LEGACY) {
            val d = dir(id)
            if (!d.exists()) continue
            FileTree.deleteRecursively(d)
            gone += name
        }
        return gone
    }

 /** Distro activa; si el fichero falta o nombra algo desconocido, la de por defecto. */
    val active: String
        get() = runCatching { activeFile.readText().trim() }.getOrNull()?.takeIf { RootfsSpec.byId(it) != null } ?: RootfsSpec.DEFAULT_ID

 /** Escritura atómica (temporal + rename). */
    fun setActive(id: String) {
        require(RootfsSpec.byId(id) != null) { "distribución desconocida" }
        linuxDir.mkdirs()
        val tmp = File(linuxDir, ".active.tmp")
        Files.deleteIfExists(tmp.toPath())
        tmp.writeText(id + "\n")
        Files.move(tmp.toPath(), activeFile.toPath(), StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING)
    }

 /**
 * Cambio de distro activa: false si [id] no existe o no está instalada, o si [busy] (sesión,
 * instalación o copia en marcha). Una distro activa por sesión.
 */
    fun switchTo(id: String, busy: Boolean): Boolean {
        if (busy || RootfsSpec.byId(id) == null || !isInstalled(id)) return false
        setActive(id)
        return true
    }

 /**
 * Migración del Debian a `linux/distros/debian/`.
 * No borra nada: solo renames atómicos. Idempotente y segura si el proceso muere a mitad: cada
 * paso mira el estado y hace solo lo que falte. El usuario no se mueve (no tenía), así
 * que la primera apertura pasa por el alta (usuario + chpasswd por stdin, root bloqueado).
 * Devuelve true si ha movido algo.
 */
    fun migrateLegacy(): Boolean {
        val oldRoot = File(linuxDir, "rootfs").toPath()
        val oldMarker = File(linuxDir, MARKER).toPath()
        val oldUser = LinuxUser.file(linuxDir).toPath()
        val id = RootfsSpec.DEFAULT_ID
        val target = dir(id)
        var moved = false
        if (Files.isDirectory(oldRoot, LinkOption.NOFOLLOW_LINKS) && !Files.exists(rootfs(id).toPath(), LinkOption.NOFOLLOW_LINKS)) {
            Files.createDirectories(target.toPath())
            Files.move(oldRoot, rootfs(id).toPath(), StandardCopyOption.ATOMIC_MOVE)
            moved = true
        }
 // La marca se mueve después del rootfs: si se corta entre medias, la siguiente pasada la mueve.
        if (Files.isRegularFile(oldMarker, LinkOption.NOFOLLOW_LINKS) && !Files.exists(oldRoot, LinkOption.NOFOLLOW_LINKS) &&
            !Files.exists(marker(id).toPath(), LinkOption.NOFOLLOW_LINKS)) {
            Files.createDirectories(target.toPath())
            Files.move(oldMarker, marker(id).toPath(), StandardCopyOption.ATOMIC_MOVE)
            moved = true
        }
 // Builds de desarrollo con el usuario en linux/user: va con su rootfs.
        if (Files.isRegularFile(oldUser, LinkOption.NOFOLLOW_LINKS) && !Files.exists(oldRoot, LinkOption.NOFOLLOW_LINKS) &&
            !Files.exists(LinuxUser.file(target).toPath(), LinkOption.NOFOLLOW_LINKS)) {
            Files.createDirectories(target.toPath())
            Files.move(oldUser, LinuxUser.file(target).toPath(), StandardCopyOption.ATOMIC_MOVE)
            moved = true
        }
        if (moved && !activeFile.exists()) setActive(id)
        return moved
    }

 /**
 * un único estado coherente, sin borrar nada.
 * 1) Rootfs completo sin marca (y sin instalación a medias en `rootfs.new`): se marca.
 * 2) Distro activa sin fijar o no instalada: se fija sola solo si hay una única instalada.
 * Devuelve true si ha cambiado algo.
 */
    fun heal(): Boolean {
        var changed = false
        for (spec in RootfsSpec.ALL) {
            val id = spec.id
            if (Files.exists(marker(id).toPath(), LinkOption.NOFOLLOW_LINKS) || !looksComplete(id)) continue
            if (Files.exists(File(dir(id), "rootfs.new").toPath(), LinkOption.NOFOLLOW_LINKS)) continue
 // Solo se escribe la marca: CREATE_NEW no sigue un enlace ni pisa nada; no se extrae nada.
            Files.write(marker(id).toPath(), "repaired\n".toByteArray(), java.nio.file.StandardOpenOption.CREATE_NEW)
            changed = true
        }
        val cur = runCatching { activeFile.readText().trim() }.getOrNull()
        if (cur == null || RootfsSpec.byId(cur) == null || !isInstalled(cur)) {
            val only = RootfsSpec.ALL.filter { isInstalled(it.id) }.singleOrNull()?.id
            if (only != null && only != cur) { setActive(only); changed = true }
        }
        return changed
    }

 /** Rootfs con un shell dentro (sin seguir enlaces: `bin/sh` suele serlo). */
    private fun looksComplete(id: String): Boolean {
        val r = rootfs(id).toPath()
        if (!Files.isDirectory(r, LinkOption.NOFOLLOW_LINKS)) return false
        return listOf("bin/sh", "usr/bin/sh", "usr/bin/bash").any { Files.exists(r.resolve(it), LinkOption.NOFOLLOW_LINKS) }
    }

    companion object {
        const val MARKER = "installed"
    }
}
