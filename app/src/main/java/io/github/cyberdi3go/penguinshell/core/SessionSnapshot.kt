/*
 * Terminal Launcher
 * Copyright (C) 2026 Terminal Launcher contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.cyberdi3go.penguinshell.core

import java.io.File

/**
 * lo que se guarda para recuperar la pantalla si Android mata la app:
 * las últimas líneas del scrollback (con límite) y el cwd. Solo en el almacenamiento privado fuera
 * de la copia ([SessionSnapshotStore], en `noBackupFilesDir`). Lógica pura.
 *
 * Nunca entra lo escrito con el eco apagado ([Line.echoOff]) ni las líneas de orden que empiezan por
 * espacio (mismas reglas que el historial, [HistoryRules]). Los textos se saneán al guardar y al leer.
 */
object SessionSnapshot {
 /** Una línea de la pantalla. [kind] es el nombre del `LineKind` de la UI; [echoOff] = escrita con eco apagado. */
    data class Line(val kind: String, val prefix: String, val text: String, val echoOff: Boolean = false)

    data class Data(val cwd: String?, val lines: List<Line>)

    const val DEFAULT_MAX_LINES = 500
    const val HARD_MAX_LINES = 2000
    const val MAX_TEXT = 4000
    const val MAX_PREFIX = 200
    const val MAX_BYTES = 1024L * 1024
    private const val MAGIC = "TLSNAP1"

 /** Ruta absoluta del invitado sin controles (o null). `~` también vale. */
    fun cleanCwd(cwd: String?): String? =
        cwd?.takeIf { it.isNotEmpty() && it.length <= 4096 && (it.startsWith("/") || it == "~" || it.startsWith("~/")) && it.none { c -> c < ' ' || c == '\u007f' } }

 /** Texto sin controles salvo ESC y tabulador (los colores ANSI de la salida se conservan). */
    private fun cleanText(s: String, max: Int) =
        s.take(max).filter { it >= ' ' && it != '\u007f' || it == '\u001b' || it == '\t' }

 /**
 * Líneas que se pueden guardar: sin eco apagado y sin órdenes con espacio inicial NI su salida (todo
 * hasta la siguiente orden: una orden que el usuario quiso privada no deja rastro); las últimas [max].
 */
    fun select(lines: List<Line>, max: Int = DEFAULT_MAX_LINES): List<Line> {
        val out = ArrayList<Line>()
        var skipping = false
        for (l in lines) {
            if (l.kind == KIND_COMMAND) skipping = l.text.startsWith(" ") || l.text.startsWith("\t")
            if (skipping || l.echoOff || l.kind !in KINDS) continue
            out += l.copy(
                prefix = cleanText(l.prefix, MAX_PREFIX).replace("\n", ""),
                text = cleanText(l.text, MAX_TEXT),
            )
        }
        return out.takeLast(max.coerceIn(1, HARD_MAX_LINES))
    }

    const val KIND_COMMAND = "Command"
    private val KINDS = setOf(KIND_COMMAND, "Output", "Error", "System")

    private fun esc(s: String): String {
        val sb = StringBuilder(s.length + 8)
        for (c in s) when (c) {
            '\\' -> sb.append("\\\\")
            '\t' -> sb.append("\\t")
            '\u001b' -> sb.append("\\e")
            else -> sb.append(c)
        }
        return sb.toString()
    }

    private fun unesc(s: String): String {
        val sb = StringBuilder(s.length)
        var i = 0
        while (i < s.length) {
            val c = s[i]
            if (c == '\\' && i + 1 < s.length) {
                when (s[i + 1]) { '\\' -> sb.append('\\'); 't' -> sb.append('\t'); 'e' -> sb.append('\u001b'); else -> sb.append(s[i + 1]) }
                i += 2
            } else { sb.append(c); i++ }
        }
        return sb.toString()
    }

    fun encode(data: Data, maxLines: Int = DEFAULT_MAX_LINES): ByteArray {
        val sel = select(data.lines, maxLines)
        val sb = StringBuilder().append(MAGIC).append('\n')
        sb.append("cwd\t").append(esc(cleanCwd(data.cwd) ?: "")).append('\n')
        for (l in sel) sb.append(l.kind).append('\t').append(esc(l.prefix)).append('\t').append(esc(l.text)).append('\n')
        val bytes = sb.toString().toByteArray(Charsets.UTF_8)
        if (bytes.size > MAX_BYTES) {
 // Demasiado grande: se queda con las últimas líneas que quepan (mitad cada vez).
            return if (sel.size > 1) encode(data, sel.size / 2) else ByteArray(0)
        }
        return bytes
    }

 /** null si el fichero no es nuestro o está roto. Revalida y sanea todo lo que lee. */
    fun decode(bytes: ByteArray, maxLines: Int = DEFAULT_MAX_LINES): Data? {
        if (bytes.isEmpty() || bytes.size > MAX_BYTES) return null
        val rows = try { String(bytes, Charsets.UTF_8).split('\n') } catch (_: Exception) { return null }
        if (rows.firstOrNull() != MAGIC) return null
        var cwd: String? = null
        val lines = ArrayList<Line>()
        for (r in rows.drop(1)) {
            if (r.isEmpty()) continue
            val parts = r.split('\t')
            if (parts[0] == "cwd") { cwd = cleanCwd(unesc(parts.getOrElse(1) { "" })); continue }
            if (parts.size != 3) continue
            val kind = parts[0].take(16).filter { it.isLetter() }
            if (kind.isEmpty()) continue
            lines += Line(kind, cleanText(unesc(parts[1]), MAX_PREFIX), cleanText(unesc(parts[2]), MAX_TEXT))
        }
        return Data(cwd, select(lines, maxLines))
    }
}

/** Fichero de la sesión guardada: [PrivateFile] (atómico, sin seguir enlaces). */
class SessionSnapshotStore(private val file: File, maxLines: Int = SessionSnapshot.DEFAULT_MAX_LINES) {
    val maxLines: Int = maxLines.coerceIn(1, SessionSnapshot.HARD_MAX_LINES)

    @Volatile var lastWriteOk: Boolean = true
        private set

    fun save(data: SessionSnapshot.Data): Boolean {
        val bytes = SessionSnapshot.encode(data, maxLines)
        lastWriteOk = bytes.isNotEmpty() && PrivateFile.writeAtomic(file, bytes)
        return lastWriteOk
    }

    fun load(): SessionSnapshot.Data? =
        PrivateFile.read(file, SessionSnapshot.MAX_BYTES)?.let { SessionSnapshot.decode(it, maxLines) }

    fun clear() { lastWriteOk = PrivateFile.delete(file) }

    companion object { const val FILE_NAME = "session.v1" }
}
