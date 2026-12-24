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
    /** Nombre sugerido del archivo de configuración. */
    fun fileName(): String = "penguinshell-config-" + stamp() + ".txt"

    private fun stamp() = LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss"))

    /** 1.2.11: escribe en el documento elegido con SAF (sin permisos). */
    fun write(context: Context, uri: Uri, text: String) {
        context.applicationContext.contentResolver.openOutputStream(uri, "wt")?.use {
            it.write(text.toByteArray(Charsets.UTF_8))
        } ?: error("no se pudo abrir el fichero")
    }

    /** Guarda el texto en Descargas (Android 10+, sin permisos). Devuelve el nombre del archivo. */
    fun exportToDownloads(context: Context, text: String): String =
        create(context, MediaStore.Downloads.EXTERNAL_CONTENT_URI, Environment.DIRECTORY_DOWNLOADS, fileName(), "text/plain") {
            it.write(text.toByteArray(Charsets.UTF_8))
        }

    /** Guarda la imagen en Imágenes, sin permisos. Devuelve el nombre del archivo. */
    fun savePicture(context: Context, picture: android.graphics.Bitmap): String =
        create(context, MediaStore.Images.Media.EXTERNAL_CONTENT_URI, Environment.DIRECTORY_PICTURES, "penguinshell-${stamp()}.png", "image/png") {
            check(picture.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it))
        }

    private fun create(context: Context, where: Uri, folder: String, name: String, type: String, write: (java.io.OutputStream) -> Unit): String {
        val values = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, name)
            put(MediaStore.MediaColumns.MIME_TYPE, type)
            put(MediaStore.MediaColumns.RELATIVE_PATH, folder)
            put(MediaStore.MediaColumns.IS_PENDING, 1)
        }
        val cr = context.applicationContext.contentResolver
        val uri = cr.insert(where, values)
            ?: error("no se pudo crear el fichero")
        try {
            cr.openOutputStream(uri)?.use(write)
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
