/*
 * Terminal Launcher
 * Copyright (C) 2026 Terminal Launcher contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.cyberdi3go.penguinshell.core

import java.io.File

/**
 * historial persistente del launcher. Un fichero de texto (una entrada por línea,
 * UTF-8) en el almacenamiento privado FUERA de la copia de seguridad (`noBackupFilesDir`), con
 * [PrivateFile] (escritura atómica, sin seguir enlaces). Todo pasa por [HistoryRules]: ni las
 * líneas con espacio inicial, ni vacías, ni con controles, ni repetidas seguidas.
 *
 * Tamaño máximo: [maxEntries] (por defecto 1000, nunca más de [HARD_MAX_ENTRIES]) y [maxBytes]
 * (por defecto 256 KiB, nunca más de [HARD_MAX_BYTES]); al pasarse se tiran las más antiguas.
 * Si no se puede escribir, el historial sigue en memoria. Hilo seguro.
 */
class HistoryStore(
    private val file: File,
    maxEntries: Int = DEFAULT_MAX_ENTRIES,
    maxBytes: Long = DEFAULT_MAX_BYTES,
) {
    val maxEntries: Int = maxEntries.coerceIn(1, HARD_MAX_ENTRIES)
    val maxBytes: Long = maxBytes.coerceIn(MIN_BYTES, HARD_MAX_BYTES)

    private val items = ArrayList<String>()
    private var loaded = false

 /** false si el último intento de escribir o borrar en disco falló (los datos siguen en memoria). */
    @Volatile var lastWriteOk: Boolean = true
        private set

    @Synchronized private fun ensureLoaded() {
        if (loaded) return
        loaded = true
        val bytes = PrivateFile.read(file, HARD_MAX_BYTES) ?: return
        val text = try { String(bytes, Charsets.UTF_8) } catch (_: Exception) { return }
 // Se revalida todo: un fichero manipulado no mete líneas prohibidas.
        text.split('\n').mapNotNull { HistoryRules.clean(it) }.forEach { add(it) }
        trimToLimits()
    }

    private fun add(line: String) { if (items.lastOrNull() != line) items += line }

    private fun trimToLimits() {
        if (items.size > maxEntries) items.subList(0, items.size - maxEntries).clear()
        var bytes = items.sumOf { it.toByteArray(Charsets.UTF_8).size + 1L }
        var drop = 0
        while (bytes > maxBytes && drop < items.size - 1) {
            bytes -= items[drop].toByteArray(Charsets.UTF_8).size + 1L
            drop++
        }
        if (drop > 0) items.subList(0, drop).clear()
    }

 /** Copia del historial, de más antiguo a más reciente. */
    @Synchronized fun entries(): List<String> { ensureLoaded(); return items.toList() }

 /**
 * Guarda [line] si cumple las reglas. [raw] es la línea tal como se tecleó (antes de recortar o
 * expandir): si empieza por espacio no se guarda aunque [line] no. true = se guardó.
 */
    @Synchronized fun append(line: String, raw: String = line): Boolean {
        if (!HistoryRules.storable(raw)) return false
        val clean = HistoryRules.clean(line) ?: return false
        ensureLoaded()
        if (items.lastOrNull() == clean) return false
        items += clean
        trimToLimits()
        persist()
        return true
    }

 /** Borra el historial en memoria y en disco. */
    @Synchronized fun clear() {
        loaded = true
        items.clear()
        lastWriteOk = PrivateFile.delete(file)
    }

    private fun persist() {
        val data = items.joinToString("\n", postfix = "\n").toByteArray(Charsets.UTF_8)
        lastWriteOk = PrivateFile.writeAtomic(file, data)
    }

    companion object {
        const val DEFAULT_MAX_ENTRIES = 1000
        const val HARD_MAX_ENTRIES = 5000
        const val DEFAULT_MAX_BYTES = 256L * 1024
        const val HARD_MAX_BYTES = 1024L * 1024
        private const val MIN_BYTES = 256L
        const val FILE_NAME = "history.v1"
    }
}
