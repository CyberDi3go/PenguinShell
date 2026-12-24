/*
 * Terminal Launcher
 * Copyright (C) 2026 Terminal Launcher contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package org.nivoshell.penguinshell.full.linux

import java.io.File
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.nio.file.attribute.PosixFilePermissions

/**
 * alta del usuario sin red, sin herramientas shadow (useradd/chpasswd) y sin proot.
 * El `--link2symlink` de proot 5.5.0 rompe link/unlink/rename del guest, así que las cuentas se
 * escriben desde la app, directamente en el rootfs: temporal en el mismo directorio + rename
 * atómico del host. El hash (sha512-crypt) lo calcula [Sha512Crypt]; nunca pasa por argv, entorno,
 * stdin del guest ni log. Las excepciones nunca llevan el hash ni la contraseña.
 */
object GuestAccounts {
    class SetupException(message: String) : Exception(message)

 /**
 * Crea (o reutiliza) [name] con uid/gid 1000, home, grupo propio, [adminGroup] si existe y la
 * entrada de shadow con [hash]. Bloquea root ('!'). Si el uid 1000 es de otro usuario, lanza [SetupException].
 */
    fun create(rootfs: File, name: String, hash: String, adminGroup: String = "sudo", lastChangeDays: Long = System.currentTimeMillis() / 86_400_000L) {
        if (!LinuxUser.isValid(name)) throw SetupException("nombre de usuario no válido: '$name'")
        require(hash.startsWith("$6$") && ':' !in hash && '\n' !in hash)
        val etc = File(rootfs, "etc")
        if (!etc.isDirectory || Files.isSymbolicLink(etc.toPath())) throw SetupException("falta /etc en el sistema")
        clearLocks(etc)
        val passwd = readLines(File(etc, "passwd"))
        if (passwd.isEmpty()) throw SetupException("/etc/passwd falta o está vacío")
        val group = readLines(File(etc, "group"))
        val shadow = readLines(File(etc, "shadow"))
        val gshadowFile = File(etc, "gshadow")
        val gshadow = if (gshadowFile.isFile) readLines(gshadowFile) else null

        val byUid = passwd.firstOrNull { it.split(':').getOrNull(2) == LinuxUser.UID.toString() }?.substringBefore(':')
        val existing = passwd.firstOrNull { it.substringBefore(':') == name }
        if (existing != null && existing.split(':').getOrNull(2) != LinuxUser.UID.toString()) {
            throw SetupException("el usuario '$name' ya existe con otro uid")
        }
        var rename: String? = null
        if (byUid != null && byUid != name) {
            throw SetupException("el uid 1000 ya es de '$byUid'")
        }
        val home = "/home/$name"
        val pwLine = "$name:x:1000:1000::$home:/bin/bash"

        val newPasswd = passwd.filter { val n = it.substringBefore(':'); n != name && n != rename } + pwLine
        var newGroup = group.filter { val n = it.substringBefore(':'); n != name && n != rename && !(it.split(':').getOrNull(2) == "1000") } +
            "$name:x:1000:"
        newGroup = newGroup.map { line ->
            val f = line.split(':').toMutableList()
            if (f.size >= 4 && f[0] == adminGroup) {
                val members = f[3].split(',').filter { it.isNotEmpty() && it != rename }.toMutableList()
                if (name !in members) members += name
                f[3] = members.joinToString(","); f.joinToString(":")
            } else line
        }
        val newShadow = shadow.filter { val n = it.substringBefore(':'); n != name && n != rename }
            .map { lockRoot(it) } + "$name:$hash:$lastChangeDays:0:99999:7:::"
        val newGshadow = gshadow?.let { gs ->
            gs.filter { val n = it.substringBefore(':'); n != name && n != rename }.map { line ->
                val f = line.split(':').toMutableList()
                if (f.size >= 4 && f[0] == adminGroup) {
                    val members = f[3].split(',').filter { it.isNotEmpty() && it != rename }.toMutableList()
                    if (name !in members) members += name
                    f[3] = members.joinToString(","); f.joinToString(":")
                } else line
            } + "$name:!::"
        }

 // Home primero (si falla, no se toca /etc).
        val homes = File(rootfs, "home")
        homes.mkdirs()
        val homeDir = File(homes, name)
        val oldHome = rename?.let { File(homes, it) }
        if (!homeDir.exists() && oldHome != null && oldHome.isDirectory && !Files.isSymbolicLink(oldHome.toPath())) {
            Files.move(oldHome.toPath(), homeDir.toPath(), StandardCopyOption.ATOMIC_MOVE)
        }
        if (!homeDir.exists()) {
            homeDir.mkdirs()
            val skel = File(etc, "skel")
            if (skel.isDirectory && !Files.isSymbolicLink(skel.toPath())) {
                skel.listFiles()?.filter { it.isFile && !Files.isSymbolicLink(it.toPath()) }?.forEach { f ->
                    runCatching { f.copyTo(File(homeDir, f.name), overwrite = false) }
                }
            }
        }
        if (!homeDir.isDirectory) throw SetupException("no se puede crear $home")
        perms(homeDir, "rwx------")

        writeAtomic(File(etc, "group"), newGroup, "rw-r--r--")
        gshadow?.let { writeAtomic(gshadowFile, newGshadow!!, "rw-------") }
        writeAtomic(File(etc, "shadow"), newShadow, "rw-------")
        writeAtomic(File(etc, "passwd"), newPasswd, "rw-r--r--")
    }

 /** root con '!' delante (equivale a `passwd -l root`). */
    fun lockRoot(line: String): String {
        val f = line.split(':').toMutableList()
        if (f.size < 2 || f[0] != "root") return line
        f[1] = when {
            f[1].startsWith("!") -> f[1]
            f[1] == "*" || f[1].isEmpty() -> "!"
            else -> "!" + f[1]
        }
        return f.joinToString(":")
    }

 /** Locks que dejaron useradd/chpasswd/dpkg al fallar con link2symlink. */
    fun clearLocks(etc: File) {
        etc.listFiles()?.filter { it.name.endsWith(".lock") || it.name == ".pwd.lock" }?.forEach {
            runCatching { Files.deleteIfExists(it.toPath()) }
        }
    }

    private fun readLines(f: File): List<String> =
        if (f.isFile && !Files.isSymbolicLink(f.toPath())) f.readLines().filter { it.isNotBlank() } else emptyList()

    private fun perms(f: File, p: String) = runCatching {
        Files.setPosixFilePermissions(f.toPath(), PosixFilePermissions.fromString(p))
    }

 /** Temporal en el mismo directorio, permisos antes de escribir, fsync y rename atómico. */
    fun writeAtomic(target: File, lines: List<String>, mode: String) =
        writeBytesAtomic(target, lines.joinToString("\n", postfix = "\n").toByteArray(Charsets.UTF_8), mode)

 /** Igual que [writeAtomic] pero con los bytes exactos (restaurar `shadow` tal cual estaba). */
    fun writeBytesAtomic(target: File, data: ByteArray, mode: String) {
        val dir = target.parentFile
        val tmp = File(dir, "." + target.name + ".tl-new")
        Files.deleteIfExists(tmp.toPath())
        try {
            Files.createFile(tmp.toPath())
            perms(tmp, mode)
            java.io.FileOutputStream(tmp).use { out ->
                out.write(data)
                out.fd.sync()
            }
            Files.move(tmp.toPath(), target.toPath(), StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING)
        } catch (e: Exception) {
            runCatching { Files.deleteIfExists(tmp.toPath()) }
            throw SetupException("no se puede escribir /etc/${target.name}: ${e.javaClass.simpleName}")
        }
    }
}
