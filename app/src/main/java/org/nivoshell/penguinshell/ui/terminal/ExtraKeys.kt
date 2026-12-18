/*
 * Terminal Launcher
 * Copyright (C) 2026 Terminal Launcher contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package org.nivoshell.penguinshell.ui.terminal

import java.text.BreakIterator
import java.util.Locale

/**
 * Lógica pura (sin Compose, probada en JVM) de las teclas especiales: Ctrl fijo, Ctrl+letra,
 * flechas y edición de la línea desde la fila adicional y el teclado físico.
 */
enum class ExtraKey(val label: String, val insert: String? = null) {
    ESC("ESC"),
    TAB("TAB"),
    CTRL("CTRL"),
    PIPE("|", "|"),
    DASH("-", "-"),
    SLASH("/", "/"),
    TILDE("~", "~"),
    LEFT("←"),
    UP("↑"),
    DOWN("↓"),
    RIGHT("→"),
}

/** Línea de órdenes mínima: texto y cursor (sin selección). */
data class EditLine(val text: String, val cursor: Int) {
    init { require(cursor in 0..text.length) { "cursor out of range" } }

    // Compose expresa la selección en unidades UTF-16. Si el IME deja el cursor
    // entre las dos mitades de un carácter, nunca cortar por ese punto.
    private val splitsPair: Boolean
        get() = cursor in 1 until text.length && text[cursor].isLowSurrogate() && text[cursor - 1].isHighSurrogate()

    internal val position: Int get() = if (splitsPair) cursor - 1 else cursor

    internal fun move(right: Boolean): Int {
        val at = position
        if (!right && (at == 0 || splitsPair)) return at
        if (right && at == text.length) return at
        // Para órdenes ASCII no crear un segmentador por cada flecha pulsada.
        val next = if (right) at + 1 else at - 1
        val start = minOf(at, next)
        if (text[start].code < 128 && (start + 1 == text.length || text[start + 1].code < 128)) {
            return next
        }
        // El segmentador de Android mantiene juntas las marcas combinantes
        // y las secuencias de emoji admitidas por la versión del sistema.
        val boundaries = BreakIterator.getCharacterInstance(Locale.ROOT)
        boundaries.setText(text)
        return if (right) boundaries.following(at) else boundaries.preceding(at)
    }
}

/** Lo que pide una tecla o un Ctrl+letra. La UI y el ViewModel lo ejecutan. */
sealed class KeyAction {
    data class Edit(val line: EditLine) : KeyAction()
    data object HistoryPrev : KeyAction()
    data object HistoryNext : KeyAction()
    data object Complete : KeyAction()
 /** Ctrl+C: cancela lo que corre y vacía la línea. */
    data object Interrupt : KeyAction()
    data object ClearScreen : KeyAction()
    data object Search : KeyAction()
    data object Escape : KeyAction()
    data object ToggleCtrl : KeyAction()
    data object None : KeyAction()
}

object ExtraKeys {
 /** Pulsar una tecla de la fila (Ctrl ya armado se trata en [ctrlCombo]). */
    fun press(key: ExtraKey, line: EditLine): KeyAction = when (key) {
        ExtraKey.ESC -> KeyAction.Escape
        ExtraKey.TAB -> KeyAction.Complete
        ExtraKey.CTRL -> KeyAction.ToggleCtrl
        ExtraKey.UP -> KeyAction.HistoryPrev
        ExtraKey.DOWN -> KeyAction.HistoryNext
        ExtraKey.LEFT -> KeyAction.Edit(line.copy(cursor = line.move(right = false)))
        ExtraKey.RIGHT -> KeyAction.Edit(line.copy(cursor = line.move(right = true)))
        ExtraKey.PIPE, ExtraKey.DASH, ExtraKey.SLASH, ExtraKey.TILDE -> KeyAction.Edit(insert(line, key.insert ?: ""))
    }

    fun insert(line: EditLine, s: String): EditLine {
        val at = line.position
        return EditLine(line.text.replaceRange(at, at, s), at + s.length)
    }

 /**
 * Ctrl + letra (bash/readline): C interrumpe, L limpia la pantalla, A/E inicio/fin,
 * U borra hasta el inicio, K hasta el final, W la palabra anterior, R búsqueda inversa.
 * Otra letra: nada (null).
 */
    fun ctrlCombo(c: Char, line: EditLine): KeyAction? = when (c.lowercaseChar()) {
        'c' -> KeyAction.Interrupt
        'l' -> KeyAction.ClearScreen
        'a' -> KeyAction.Edit(line.copy(cursor = 0))
        'e' -> KeyAction.Edit(line.copy(cursor = line.text.length))
        'b' -> press(ExtraKey.LEFT, line)
        'f' -> press(ExtraKey.RIGHT, line)
        'u' -> KeyAction.Edit(EditLine(line.text.substring(line.position), 0))
        'k' -> KeyAction.Edit(EditLine(line.text.substring(0, line.position), line.position))
        'w' -> KeyAction.Edit(deleteWordBefore(line))
        'r' -> KeyAction.Search
 // Ctrl+D como en readline: borra el carácter bajo el cursor; con la línea vacía no hace
 // nada en el launcher (en la sesión Linux ya va al pty como EOF, ver LocalLine.ctrlGoesToPty).
        'd' -> if (line.cursor < line.text.length) {
            KeyAction.Edit(EditLine(line.text.removeRange(line.position, line.move(right = true)), line.position))
        } else KeyAction.None
        else -> null
    }

 /** Ctrl+W: borra los espacios y la palabra justo antes del cursor. */
    fun deleteWordBefore(line: EditLine): EditLine {
        var i = line.position
        while (i > 0 && line.text[i - 1].isWhitespace()) i--
        while (i > 0 && !line.text[i - 1].isWhitespace()) i--
        return EditLine(line.text.removeRange(i, line.position), i)
    }

 /**
 * Carácter que el teclado acaba de escribir en el cursor (uno solo), o null si el cambio
 * es otra cosa (borrar, pegar, autocompletar del IME…). Sirve para Ctrl fijo + letra del IME.
 */
    fun typedChar(old: EditLine, newText: String): Char? {
        if (newText.length != old.text.length + 1) return null
        val at = old.cursor
        if (!newText.regionMatches(0, old.text, 0, at)) return null
        if (!newText.regionMatches(at + 1, old.text, at, old.text.length - at)) return null
        return newText[at]
    }
}

/** 1.3.0: medidas de la terminal según el ancho (móvil, móvil grande, tablet, 4K 32:9). */
object TerminalLayout {
 /** Margen lateral: 4 dp en el móvil (como la 1.1.0), algo más en tablet y ultrapanorámica. */
    fun sideMarginDp(widthDp: Float): Float = when {
        widthDp >= 1600f -> 24f
        widthDp >= 840f -> 12f
        else -> 4f
    }

 /** Interlineado: ~1,4 (igual que antes a 13-19 sp), más aire con letra pequeña y menos con grande. */
    fun lineHeightFactor(fontSizeSp: Float): Float = when {
        fontSizeSp < 13f -> 1.45f
        fontSizeSp >= 22f -> 1.3f
        fontSizeSp >= 20f -> 1.35f
        else -> 1.4f
    }

}

/**
 * 1.3.0: navegación del historial con ↑/↓ (fila extra, teclado físico o deslizar), sacada del
 * ViewModel para probarla. ↑ desde la línea nueva guarda lo escrito como borrador; ↓ al pasar
 * la orden más reciente lo devuelve. Devuelve el texto a poner en la línea, o null si no cambia.
 */
class HistoryCursor {
    var index = -1
        private set
    private var draft = ""

    fun prev(history: List<String>, current: String): String? {
        if (history.isEmpty()) return null
        if (index == -1) {
            draft = current
            index = history.size - 1
        } else if (index > 0) {
            index--
        }
        index = index.coerceIn(0, history.size - 1)
        return history[index]
    }

    fun next(history: List<String>): String? {
        if (index == -1) return null
        return if (index < history.size - 1) {
            index++
            history[index]
        } else {
            index = -1
            draft
        }
    }

    fun reset() {
        index = -1
        draft = ""
    }
}
