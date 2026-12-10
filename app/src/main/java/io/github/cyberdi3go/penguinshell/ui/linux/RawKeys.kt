/*
 * Terminal Launcher
 * Copyright (C) 2026 Terminal Launcher contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.cyberdi3go.penguinshell.ui.linux

import android.view.KeyEvent

/**
 * entrada cruda al pty durante la pantalla completa (nano, vim, less, htop).
 * Lógica pura (sin vistas): teclas del teclado en pantalla y físico → bytes exactos.
 */
object RawKeys {
    const val ENTER = "\r"
    const val DEL = "\u007F"

 /** Texto confirmado por el IME: el salto de línea es Intro (`\r`), el resto va tal cual. */
    fun text(s: String): String = s.replace("\r\n", "\r").replace('\n', '\r')

 /**
 * Qué mandar al pty por una tecla. [unicode] = carácter ya resuelto con las teclas modificadoras
 * (0 si no hay). null = esa tecla no manda nada.
 */
    fun key(
        keyCode: Int,
        unicode: Int,
        ctrl: Boolean = false,
        alt: Boolean = false,
        shift: Boolean = false,
        appCursor: Boolean = false,
    ): String? {
        when (keyCode) {
            KeyEvent.KEYCODE_ENTER, KeyEvent.KEYCODE_NUMPAD_ENTER -> return ENTER
            KeyEvent.KEYCODE_DEL -> return DEL
            KeyEvent.KEYCODE_FORWARD_DEL -> return "\u001B[3~"
            KeyEvent.KEYCODE_TAB -> return if (shift) "\u001B[Z" else "\t"
            KeyEvent.KEYCODE_ESCAPE -> return "\u001B"
            KeyEvent.KEYCODE_DPAD_UP -> return SessionKeys.arrow(SessionKeys.UP, appCursor)
            KeyEvent.KEYCODE_DPAD_DOWN -> return SessionKeys.arrow(SessionKeys.DOWN, appCursor)
            KeyEvent.KEYCODE_DPAD_RIGHT -> return SessionKeys.arrow(SessionKeys.RIGHT, appCursor)
            KeyEvent.KEYCODE_DPAD_LEFT -> return SessionKeys.arrow(SessionKeys.LEFT, appCursor)
            KeyEvent.KEYCODE_PAGE_UP -> return "\u001B[5~"
            KeyEvent.KEYCODE_PAGE_DOWN -> return "\u001B[6~"
            KeyEvent.KEYCODE_MOVE_HOME -> return if (appCursor) "\u001BOH" else "\u001B[H"
            KeyEvent.KEYCODE_MOVE_END -> return if (appCursor) "\u001BOF" else "\u001B[F"
            KeyEvent.KEYCODE_INSERT -> return "\u001B[2~"
        }
        if (ctrl && keyCode in KeyEvent.KEYCODE_A..KeyEvent.KEYCODE_Z) {
            return SessionKeys.ctrl('a' + (keyCode - KeyEvent.KEYCODE_A))
        }
        if (unicode in 0x20..0x10FFFF && unicode != 0x7F) {
            val s = String(Character.toChars(unicode))
            return if (alt) "\u001B$s" else s
        }
        return null
    }

 /** Edición de la composición del IME como pulsaciones: borra lo que sobra del anterior y escribe lo nuevo. */
    fun composeDiff(previous: String, next: String): String {
        var p = 0
        while (p < previous.length && p < next.length && previous[p] == next[p]) p++
        return DEL.repeat(previous.length - p) + text(next.substring(p))
    }

 /**
 * Con Ctrl fijo armado (fila extra), una sola letra se convierte en su carácter de control
 * (^X = 0x18, ^O = 0x0F, ^C = 0x03); lo demás pasa igual.
 */
    fun resolve(s: String, ctrlArmed: Boolean): String {
        if (ctrlArmed && s.length == 1) SessionKeys.ctrl(s[0])?.let { return it }
        return s
    }
}
