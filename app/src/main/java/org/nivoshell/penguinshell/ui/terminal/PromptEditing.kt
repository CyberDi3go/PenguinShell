// SPDX-License-Identifier: GPL-3.0-or-later
package org.nivoshell.penguinshell.ui.terminal

import android.view.KeyEvent
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import org.nivoshell.penguinshell.ui.linux.RawKeys

/** Edición de una selección local. Las teclas sin selección conservan su ruta habitual. */
internal object PromptEditing {
    fun extraKey(value: TextFieldValue, key: ExtraKey): TextFieldValue? {
        if (value.selection.collapsed) return null
        return when (key) {
            ExtraKey.LEFT -> value.copy(selection = TextRange(start(value)), composition = null)
            ExtraKey.RIGHT -> value.copy(selection = TextRange(end(value)), composition = null)
            else -> key.insert?.let { replace(value, it) }
        }
    }

    fun control(value: TextFieldValue, letter: Char): TextFieldValue? {
        if (value.selection.collapsed) return null
        return when (letter) {
            'b' -> extraKey(value, ExtraKey.LEFT)
            'f' -> extraKey(value, ExtraKey.RIGHT)
            'd', 'w' -> replace(value, "")
            else -> null
        }
    }

    // Los extremos del IME se miden en UTF-16 y pueden venir en orden inverso.
    private fun start(value: TextFieldValue) = EditLine(value.text, value.selection.min).position

    private fun end(value: TextFieldValue): Int {
        val until = value.selection.max
        return if (EditLine(value.text, until).position != until) until + 1 else until
    }

    private fun replace(value: TextFieldValue, replacement: String): TextFieldValue {
        val from = start(value)
        return TextFieldValue(value.text.replaceRange(from, end(value), replacement), TextRange(from + replacement.length))
    }

    // Mantener Ctrl+D para borrar no debe enviar además EOF al quedar vacía la línea.
    fun suppressRepeat(letter: Char, repeat: Int, empty: Boolean): Boolean =
        repeat > 0 && (letter == 'c' || (letter == 'd' && empty))

    /** Un programa interactivo puede leer teclas sin activar una pantalla alternativa. */
    fun rawNavigation(keyCode: Int, shift: Boolean): String? = when (keyCode) {
        KeyEvent.KEYCODE_FORWARD_DEL, KeyEvent.KEYCODE_INSERT,
        KeyEvent.KEYCODE_MOVE_HOME, KeyEvent.KEYCODE_MOVE_END,
        KeyEvent.KEYCODE_PAGE_UP, KeyEvent.KEYCODE_PAGE_DOWN -> RawKeys.key(keyCode, 0)
        KeyEvent.KEYCODE_TAB -> if (shift) RawKeys.key(keyCode, 0, shift = true) else null
        else -> null
    }

    /** Con una línea llena, dejar al menos una barra visible en la última columna. */
    fun cursorWidth(left: Float, cell: Float, viewport: Float, minimum: Float): Float {
        if (viewport <= 0f) return 0f
        val room = (viewport - left.coerceAtLeast(0f)).coerceAtLeast(minimum)
        return minOf(viewport, room, cell)
    }
}
