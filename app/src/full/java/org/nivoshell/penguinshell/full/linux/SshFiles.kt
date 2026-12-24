// SPDX-License-Identifier: GPL-3.0-or-later
package org.nivoshell.penguinshell.full.linux

import org.nivoshell.penguinshell.sysadmin.SshConfig
import java.io.File
import java.nio.ByteBuffer
import java.nio.file.Files
import java.nio.file.LinkOption
import java.nio.file.attribute.PosixFilePermissions

/**
 * Escribe los servidores guardados en `~/.ssh` de Debian. El fichero `config` es del usuario: solo se
 * le añade una vez la línea `Include`, conservando el resto byte a byte, y nunca se siguen enlaces.
 */
internal object SshFiles {
    private const val MAX = 512 * 1024

    /** null = hecho; si no, el motivo. */
    fun write(rootfs: File, user: String, text: String): String? = try {
        val home = File(Bootstrap.dir(rootfs, "home"), user)
        if (!Files.isDirectory(home.toPath(), LinkOption.NOFOLLOW_LINKS)) "Falta tu carpeta personal en Debian."
        else {
            val existed = Files.exists(File(home, ".ssh").toPath(), LinkOption.NOFOLLOW_LINKS)
            val dir = Bootstrap.dir(rootfs, "home/$user/.ssh")
            if (!existed) Files.setPosixFilePermissions(dir.toPath(), PosixFilePermissions.fromString("rwx------"))
            val own = File(dir, SshConfig.FILE)
            if (read(own) != text) Bootstrap.writeAtomic(own, text)
            val config = File(dir, "config")
            SshConfig.withInclude(read(config).orEmpty())?.let { Bootstrap.writeAtomic(config, it) }
            null
        }
    } catch (_: Exception) {
        "No se ha podido escribir en ~/.ssh de Debian. Si tu fichero config es un enlace, conviértelo en un fichero normal."
    }

    /** null = no existe. Falla si es un enlace, es enorme o no es texto: entonces no se toca. */
    private fun read(f: File): String? {
        if (!Files.exists(f.toPath(), LinkOption.NOFOLLOW_LINKS)) return null
        require(Files.isRegularFile(f.toPath(), LinkOption.NOFOLLOW_LINKS) && f.length() <= MAX)
        return Charsets.UTF_8.newDecoder().decode(ByteBuffer.wrap(f.readBytes())).toString()
    }
}
