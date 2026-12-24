/*
 * Terminal Launcher
 * Copyright (C) 2026 Terminal Launcher contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package org.nivoshell.penguinshell.data

import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.os.Environment
import android.provider.MediaStore
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter

/** Entrada/salida del archivo de configuración: Descargas por MediaStore y SAF. Sin permisos. */
object ConfigIo {
    /** Guarda el texto en Descargas (Android 10+, sin permisos). Devuelve el nombre del archivo. */
    /** Nombre sugerido del archivo de configuración. */
    fun fileName(): String = "terminal-launcher-config-" +
        LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss")) + ".txt"

    /** 1.2.11: escribe en el documento elegido con SAF (sin permisos). */
    fun write(context: Context, uri: Uri, text: String) {
        context.applicationContext.contentResolver.openOutputStream(uri, "wt")?.use {
            it.write(text.toByteArray(Charsets.UTF_8))
        } ?: error("no se pudo abrir el fichero")
    }

    fun exportToDownloads(context: Context, text: String): String {
        val name = fileName()
        val values = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, name)
            put(MediaStore.MediaColumns.MIME_TYPE, "text/plain")
            put(MediaStore.MediaColumns.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS)
            put(MediaStore.MediaColumns.IS_PENDING, 1)
        }
        val cr = context.applicationContext.contentResolver
        val uri = cr.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
            ?: error("no se pudo crear el fichero")
        try {
            cr.openOutputStream(uri)?.use { it.write(text.toByteArray(Charsets.UTF_8)) }
                ?: error("no se pudo escribir el fichero")
            cr.update(uri, ContentValues().apply { put(MediaStore.MediaColumns.IS_PENDING, 0) }, null, null)
        } catch (e: Exception) {
            cr.delete(uri, null, null)
            throw e
        }
        return name
    }

    /** Lee como mucho MAX_BYTES + 1 (así el parser detecta «demasiado grande» sin leerlo entero). */
    fun read(context: Context, uri: Uri): ByteArray {
        return context.applicationContext.contentResolver.openInputStream(uri)?.use { s ->
            val limit = ConfigParser.MAX_BYTES + 1
            val out = java.io.ByteArrayOutputStream()
            val buf = ByteArray(8192)
            while (out.size() < limit) {
                val r = s.read(buf, 0, minOf(buf.size, limit - out.size()))
                if (r < 0) break
                out.write(buf, 0, r)
            }
            out.toByteArray()
        } ?: error("no se pudo abrir el fichero")
    }
}
