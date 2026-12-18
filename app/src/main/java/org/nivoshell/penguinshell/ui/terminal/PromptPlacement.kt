// SPDX-License-Identifier: GPL-3.0-or-later
package org.nivoshell.penguinshell.ui.terminal

/** Solo importa el espacio útil después de márgenes, teclado y zoom, en píxeles. */
internal object PromptPlacement {
    fun fits(width: Int, prompt: Int, inputRoom: Int): Boolean =
        prompt == 0 || width - prompt >= inputRoom

    fun heightLimit(height: Int, line: Int): Int =
        if (height == Int.MAX_VALUE) height else (height - line).coerceAtLeast(0)
}
