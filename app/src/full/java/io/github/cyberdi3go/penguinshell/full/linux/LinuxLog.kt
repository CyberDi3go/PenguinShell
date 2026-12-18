package io.github.cyberdi3go.penguinshell.full.linux

import io.github.cyberdi3go.penguinshell.core.PrivateFile
import java.io.File
import java.nio.file.Files
import java.nio.file.attribute.PosixFilePermissions

/**
 * Log privado de arranque y de la oferta de paquetes: `last-start.log` (0600) en almacenamiento
 * privado fuera de la copia (`noBackupFilesDir/linux` o un equivalente en tests). Máximo
 * [MAX_BYTES]: al pasarse se queda solo con la mitad más reciente. Lectura y escritura con
 * [PrivateFile] (sin seguir enlaces; un enlace en el destino se reemplaza, nunca se sigue).
 * Solo lleva la orden de proot, su lista blanca de variables y `host=`; nunca secretos ni el
 * entorno completo.
 */
class LinuxLog(dir: File) {
    val file = File(dir, NAME)

    @Synchronized
    fun append(text: String) {
        val prev = PrivateFile.read(file, MAX_BYTES + 64 * 1024L)?.toString(Charsets.UTF_8) ?: ""
        val all = prev + text
        val kept = if (all.length > MAX_BYTES) all.takeLast((MAX_BYTES / 2).toInt()) else all
        PrivateFile.writeAtomic(file, kept.toByteArray(Charsets.UTF_8))
        try { Files.setPosixFilePermissions(file.toPath(), PosixFilePermissions.fromString("rw-------")) } catch (_: Exception) { }
    }

    /** Últimas [lines] líneas, o null si no hay log. */
    @Synchronized
    fun tail(lines: Int = TAIL_LINES): String? {
        val bytes = PrivateFile.read(file, MAX_BYTES + 64 * 1024L) ?: return null
        val all = String(bytes, Charsets.UTF_8).lines().let { if (it.lastOrNull() == "") it.dropLast(1) else it }
        return if (all.isEmpty()) null else all.takeLast(lines).joinToString("\n")
    }

    companion object {
        const val NAME = "last-start.log"
        const val MAX_BYTES = 256L * 1024
        const val TAIL_LINES = 200
        /** Subcarpeta bajo `noBackupFilesDir` (o el equivalente de tests). */
        const val DIR_NAME = "linux"
    }
}
