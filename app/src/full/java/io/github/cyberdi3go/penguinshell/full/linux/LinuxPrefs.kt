/*
 * Terminal Launcher
 * Copyright (C) 2026 Terminal Launcher contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.cyberdi3go.penguinshell.full.linux

import io.github.cyberdi3go.penguinshell.core.IdlePolicy
import java.io.File
import java.io.FileOutputStream
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.nio.file.attribute.PosixFilePermissions

/**
 * ajustes privados de Linux en el almacenamiento interno de la app (0600):
 * minutos de inactividad, último cwd (solo la ruta) y la oferta única de paquetes.
 * Nunca guarda contraseñas, nonces ni órdenes. Escritura atómica (temporal + fsync + rename).
 */
class LinuxPrefs(private val file: File) {
 /**
 * NONE = preguntar; QUEUED = «sí», se instala en el siguiente arranque;
 * DONE = instalados (apt 0 y dpkg los tres); DECLINED = «no» para siempre. ACCEPTED es de la
 * (se escribía en la PTY con sudo y podía fallar): se trata como NONE y se vuelve a ofrecer.
 */
    enum class Offer { NONE, ACCEPTED, DECLINED, QUEUED, DONE }

    private val lock = Any()

    private fun load(): MutableMap<String, String> = synchronized(lock) {
        val m = LinkedHashMap<String, String>()
        runCatching {
            if (file.isFile) file.readLines().forEach { l ->
                val i = l.indexOf('=')
                if (i > 0) m[l.substring(0, i)] = l.substring(i + 1)
            }
        }
        m
    }

    private fun save(m: Map<String, String>): Unit = synchronized(lock) {
        file.parentFile?.mkdirs()
        val tmp = File(file.parentFile, file.name + ".tmp")
        FileOutputStream(tmp).use { out ->
            out.write(m.entries.joinToString("") { "${it.key}=${it.value}\n" }.toByteArray(Charsets.UTF_8))
            out.fd.sync()
        }
        runCatching { Files.setPosixFilePermissions(tmp.toPath(), PosixFilePermissions.fromString("rw-------")) }
        Files.move(tmp.toPath(), file.toPath(), StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE)
        Unit
    }

    private fun put(key: String, value: String?): Unit = synchronized(lock) {
        val m = load()
        if (value == null) m.remove(key) else m[key] = value
        save(m)
    }

 /** «versión:identidad del rootfs» de la última migración ([LinuxMigration]). */
    var migration: String?
        get() = load()["migration"]
        set(v) = put("migration", v?.filter { it.isLetterOrDigit() || it in ":=,()-?" })

    var idleMinutes: Int
        get() = load()["idle"]?.toIntOrNull()?.let { IdlePolicy.clamp(it) } ?: IdlePolicy.DEFAULT_MINUTES
        set(v) = put("idle", IdlePolicy.clamp(v).toString())

 /** Ruta absoluta del invitado (sin saltos de línea ni controles) o null. */
    var cwd: String?
        get() = load()["cwd"]?.takeIf { validPath(it) }
        set(v) = put("cwd", v?.takeIf { validPath(it) })

    var offer: Offer
        get() = runCatching { Offer.valueOf(load()["offer"] ?: "NONE") }.getOrDefault(Offer.NONE)
        set(v) = put("offer", v.name)

    companion object {
        fun validPath(p: String): Boolean =
            p.startsWith('/') && p.length <= 4096 && p.none { it < ' ' || it == '\u007f' }
    }
}
