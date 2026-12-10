/*
 * Terminal Launcher
 * Copyright (C) 2026 Terminal Launcher contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.cyberdi3go.penguinshell.core

/**
 * reglas ÚNICAS de qué entra en el historial (memoria del launcher, disco y predictor
 * de la sesión Linux). Lógica pura, sin Android.
 *
 * - Una línea que empieza por espacio (o tabulador) no se guarda en ningún sitio (como
 * `HISTCONTROL=ignorespace`). Se comprueba sobre la línea CRUDA, antes de recortar nada.
 * - Las vacías, las que solo llevan blancos y las que traen saltos de línea o controles tampoco.
 * - Lo escrito con el eco del pty apagado no se guarda nunca. El estado sale de termios (ECHO, vía
 * `ShellSession.echoEnabled()`), no del texto del prompt; si no se sabe (`null`), no se guarda.
 * - Nunca se escribe una línea guardada en un log.
 */
object HistoryRules {
 /** Longitud máxima de una entrada (como `LocalStore.MAX_TEXT`). */
    const val MAX_LINE = 2000

 /** ¿Puede entrar esta línea cruda en el historial? */
    fun storable(raw: String): Boolean {
        if (raw.isEmpty()) return false
        val c = raw[0]
        if (c == ' ' || c == '\t') return false
        if (raw.isBlank()) return false
        return raw.none { it < ' ' && it != '\t' || it == '\u007f' }
    }

 /** La entrada tal y como se guarda (sin blancos finales y acotada), o null si no se guarda. */
    fun clean(raw: String): String? =
        if (storable(raw)) raw.trimEnd().take(MAX_LINE).takeIf { it.isNotEmpty() } else null

 /**
 * ¿Se puede guardar lo que se escribe en el stdin de una orden en marcha? Solo con el eco
 * encendido de forma comprobada. `null` (no se sabe) y `false` (eco apagado) no guardan.
 */
    fun echoAllowsRecording(echo: Boolean?): Boolean = echo == true

 /** `history clear` y `history -c` (y nada más) borran todo lo guardado. */
    fun isClearCommand(line: String): Boolean {
        val t = line.trim().split(Regex("\\s+"))
        return t.size == 2 && t[0] == "history" && (t[1] == "clear" || t[1] == "-c")
    }
}
