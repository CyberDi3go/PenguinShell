/*
 * Terminal Launcher
 * Copyright (C) 2026 Terminal Launcher contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.cyberdi3go.penguinshell.ui.terminal

/**
 * señal de error de la última orden en el prompt. NO se muestra ningún número:
 * como mucho, el símbolo final (`$` o `#`) se pinta en el color de error del tema si la orden falló.
 */
object ExitCodeFormat {
 /** nunca hay texto de código delante del prompt. */
    fun badge(@Suppress("UNUSED_PARAMETER") code: Int?): String = ""

    fun failed(code: Int?): Boolean = code != null && code != 0

 /** Índice del símbolo `$`/`#` del prompt (el último antes del espacio final), o -1. */
    fun symbolIndex(prompt: String): Int {
        val t = prompt.trimEnd()
        if (t.isEmpty()) return -1
        val i = t.length - 1
        return if (t[i] == '$' || t[i] == '#') i else -1
    }
}
