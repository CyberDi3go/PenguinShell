/*
 * Terminal Launcher
 * Copyright (C) 2026 Terminal Launcher contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.cyberdi3go.penguinshell.ui.linux

import io.github.cyberdi3go.penguinshell.ui.terminal.ExtraKey

/** 2.0.0-alpha1: lo que se manda al pty por cada tecla durante una sesión Linux. Lógica pura. */
object SessionKeys {
    const val ENTER = "\n"
    const val TAB = "\t"
    const val ESC = "\u001B"
    const val UP = "\u001B[A"
    const val DOWN = "\u001B[B"
    const val RIGHT = "\u001B[C"
    const val LEFT = "\u001B[D"

 /** Retroceso: DEL (0x7f), el carácter de borrado que espera bash por defecto en un pty. */
    const val BACKSPACE = "\u007F"

 /**
 * Retroceso (teclado físico o en pantalla) va al shell solo en sesión Linux y con la línea
 * local vacía; si hay texto local, borra en la línea local como siempre.
 */
    fun backspaceGoesToSession(linux: Boolean, localText: String): Boolean = linux && localText.isEmpty()

 /**
 * Secuencia de una tecla de la fila extra, o null si no se manda nada: CTRL arma el Ctrl fijo
 * y `|`, `-`, `/` se escriben en la línea local (se envían con Intro).
 */
    fun forKey(key: ExtraKey): String? = when (key) {
        ExtraKey.ESC -> ESC
        ExtraKey.TAB -> TAB
        ExtraKey.UP -> UP
        ExtraKey.DOWN -> DOWN
        ExtraKey.RIGHT -> RIGHT
        ExtraKey.LEFT -> LEFT
        ExtraKey.CTRL, ExtraKey.PIPE, ExtraKey.DASH, ExtraKey.SLASH, ExtraKey.TILDE -> null
    }

 /** flecha en modo aplicación (DECCKM, `ESC O x`) si la pide la pantalla completa. */
    fun arrow(seq: String, appCursor: Boolean): String =
        if (appCursor && seq.length == 3 && seq.startsWith("\u001B[") && seq[2] in "ABCD") "\u001BO" + seq[2] else seq

 /** Ctrl+letra como carácter de control (código & 0x1f): Ctrl+C = 0x03, Ctrl+D = 0x04… null si no aplica. */
    fun ctrl(c: Char): String? {
        val u = c.uppercaseChar()
        return if (u in 'A'..'Z' || u in '@'..'_') (u.code and 0x1F).toChar().toString() else null
    }
}
