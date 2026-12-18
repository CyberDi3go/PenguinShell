/*
 * Terminal Launcher
 * Copyright (C) 2026 Terminal Launcher contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.cyberdi3go.penguinshell.core

import java.io.File
import java.io.IOException
import java.nio.file.Files
import java.nio.file.LinkOption
import java.nio.file.StandardCopyOption
import java.nio.file.StandardOpenOption
import java.nio.file.attribute.BasicFileAttributes

/**
 * lectura y escritura de ficheros privados de la app (historial, sesión guardada) sin seguir
 * enlaces y de forma atómica: se escribe un temporal nuevo (`CREATE_NEW` + `NOFOLLOW_LINKS`) y se
 * renombra sobre el destino (un enlace en el destino se REEMPLAZA, nunca se sigue). Un directorio
 * padre que sea un enlace se rechaza. Lógica pura (java.nio), probada en JVM.
 */
object PrivateFile {
    private val NOFOLLOW = arrayOf(LinkOption.NOFOLLOW_LINKS)

    private fun attrs(f: File): BasicFileAttributes? =
        try { Files.readAttributes(f.toPath(), BasicFileAttributes::class.java, *NOFOLLOW) } catch (_: IOException) { null }

 /** El directorio existe (se crea si falta) y es un directorio real, no un enlace. */
    private fun realDir(dir: File?): Boolean {
        if (dir == null) return false
        val a = attrs(dir)
        if (a == null) { if (!dir.mkdirs() && !dir.isDirectory) return false }
        val b = attrs(dir) ?: return false
        return b.isDirectory && !b.isSymbolicLink
    }

 /** Bytes del fichero, o null si no existe, no es un fichero normal (enlace incluido) o pasa de [maxBytes]. */
    fun read(file: File, maxBytes: Long): ByteArray? {
        val parent = file.absoluteFile.parentFile
        val pa = parent?.let { attrs(it) } ?: return null
        if (!pa.isDirectory || pa.isSymbolicLink) return null
        val a = attrs(file) ?: return null
        if (!a.isRegularFile || a.isSymbolicLink || a.size() > maxBytes) return null
        return try {
            Files.newInputStream(file.toPath(), LinkOption.NOFOLLOW_LINKS).use { it.readBytes() }
                .takeIf { it.size <= maxBytes }
        } catch (_: IOException) { null }
    }

 /** Escribe [data] con temporal + rename atómico. false si algo no cuadra (no se toca el destino). */
    fun writeAtomic(file: File, data: ByteArray): Boolean {
        val abs = file.absoluteFile
        val dir = abs.parentFile
        if (!realDir(dir)) return false
        val tmp = File(dir, abs.name + ".tmp")
        return try {
            Files.deleteIfExists(tmp.toPath()) // si fuera un enlace, se borra el enlace, no su destino
            Files.newOutputStream(
                tmp.toPath(), StandardOpenOption.CREATE_NEW, StandardOpenOption.WRITE, LinkOption.NOFOLLOW_LINKS,
            ).use { it.write(data); it.flush() }
            Files.move(tmp.toPath(), abs.toPath(), StandardCopyOption.ATOMIC_MOVE)
            true
        } catch (_: IOException) {
            runCatching { Files.deleteIfExists(tmp.toPath()) }
            false
        }
    }

 /** Borra el fichero (y su temporal). Si es un enlace, borra el enlace y no su destino. */
    fun delete(file: File): Boolean {
        val abs = file.absoluteFile
        val tmp = File(abs.parentFile, abs.name + ".tmp")
        val pa = abs.parentFile?.let { attrs(it) }
        if (pa != null && pa.isSymbolicLink) return false // directorio padre enlazado: no se toca nada
        runCatching { Files.deleteIfExists(tmp.toPath()) }
        return try { Files.deleteIfExists(abs.toPath()); true } catch (_: IOException) { false }
    }
}
