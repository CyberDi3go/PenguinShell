/*
 * Terminal Launcher
 * Copyright (C) 2026 Terminal Launcher contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.cyberdi3go.penguinshell.core

/**
 * orden desconocida (paso 5 del reparto), con Linux parado o arrancado: el
 * mismo texto que la bash del rootfs (`bash: grok: command not found`, comprobado con Debian
 * bash 5.2), código 127, y «Did you mean» atenuado en una segunda línea. No abre apps por
 * parecido ni ejecuta nada. El nombre se sanea: sin ESC, controles C0/C1 ni marcas de dirección.
 */
object NotFound {
    const val CODE = 127
    const val MAX_NAME = 64

    fun sanitize(name: String): String {
        val sb = StringBuilder()
        for (ch in name) {
            val c = ch.code
            if (c < 0x20 || c == 0x7f || c in 0x80..0x9f || c == 0x2028 || c == 0x2029 || c in 0x202a..0x202e ||
                c in 0x2066..0x2069 || c == 0x200e || c == 0x200f) continue
            sb.append(ch)
            if (sb.length >= MAX_NAME) break
        }
        return sb.toString()
    }

    fun line(name: String): String = "bash: ${sanitize(name)}: command not found"

    fun result(name: String, didYouMean: String? = null): CommandResult = CommandResult(
        listOfNotNull(
            OutputLine(line(name), OutputLine.Kind.STDERR),
            didYouMean?.let { OutputLine("Did you mean '${sanitize(it)}'?", OutputLine.Kind.INFO) },
        ),
        exitCode = CODE,
    )
}
