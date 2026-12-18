/*
 * Terminal Launcher
 * Copyright (C) 2026 Terminal Launcher contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.cyberdi3go.penguinshell.ui.terminal

/**
 * Lógica pura (sin Compose, probada en JVM) de las teclas especiales: Ctrl fijo, Ctrl+letra,
 * flechas y edición de la línea. ya no hay fila de teclas en pantalla; estas
 * acciones llegan por gestos ([LineGestureTracker]), teclado físico y la sesión Linux ([ExtraKey]).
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
        ExtraKey.LEFT -> KeyAction.Edit(line.copy(cursor = (line.cursor - 1).coerceAtLeast(0)))
        ExtraKey.RIGHT -> KeyAction.Edit(line.copy(cursor = (line.cursor + 1).coerceAtMost(line.text.length)))
        ExtraKey.PIPE, ExtraKey.DASH, ExtraKey.SLASH, ExtraKey.TILDE -> KeyAction.Edit(insert(line, key.insert ?: ""))
    }

    fun insert(line: EditLine, s: String): EditLine =
        EditLine(line.text.substring(0, line.cursor) + s + line.text.substring(line.cursor), line.cursor + s.length)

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
        'u' -> KeyAction.Edit(EditLine(line.text.substring(line.cursor), 0))
        'k' -> KeyAction.Edit(EditLine(line.text.substring(0, line.cursor), line.cursor))
        'w' -> KeyAction.Edit(deleteWordBefore(line))
        'r' -> KeyAction.Search
 // Ctrl+D como en readline: borra el carácter bajo el cursor; con la línea vacía no hace
 // nada en el launcher (en la sesión Linux ya va al pty como EOF, ver LocalLine.ctrlGoesToPty).
        'd' -> if (line.cursor < line.text.length) {
            KeyAction.Edit(EditLine(line.text.removeRange(line.cursor, line.cursor + 1), line.cursor))
        } else KeyAction.None
        else -> null
    }

 /** Ctrl+W: borra los espacios y la palabra justo antes del cursor. */
    fun deleteWordBefore(line: EditLine): EditLine {
        var i = line.cursor
        while (i > 0 && line.text[i - 1] == ' ') i--
        while (i > 0 && line.text[i - 1] != ' ') i--
        return EditLine(line.text.substring(0, i) + line.text.substring(line.cursor), i)
    }

 /**
 * Carácter que el teclado acaba de escribir en el cursor (uno solo), o null si el cambio
 * es otra cosa (borrar, pegar, autocompletar del IME…). Sirve para Ctrl fijo + letra del IME.
 */
    fun typedChar(old: EditLine, newText: String): Char? {
        if (newText.length != old.text.length + 1) return null
        val c = newText[old.cursor.coerceAtMost(newText.length - 1)]
        val rebuilt = old.text.substring(0, old.cursor) + c + old.text.substring(old.cursor)
        return c.takeIf { rebuilt == newText }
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
