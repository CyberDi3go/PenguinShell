/*
 * Terminal Launcher
 * Copyright (C) 2026 Terminal Launcher contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.cyberdi3go.penguinshell.ui.linux

/**
 * Retroceso del teclado en pantalla con la línea local vacía durante una sesión Linux.
 *
 * Muchos IME no mandan ninguna tecla al borrar en un campo vacío, así que el borrado nunca llegaría
 * al shell. Solo en modo sesión, el campo de texto lleva delante un carácter invisible ([CHAR]):
 * si desaparece con la línea vacía, el usuario ha pulsado Retroceso y se manda DEL al pty.
 *
 * El centinela vive solo dentro del campo (InputLine): el ViewModel nunca lo ve, no se envía, no se
 * pinta ([visibleOffset]/[fieldOffset] lo saltan) y el cursor no puede quedar delante de él.
 * Lógica pura, sin Compose (se prueba en JVM).
 */
object SessionSentinel {
 /** NBSP: los IME lo tratan como carácter real y lo borran; ZWSP a menudo se ignora (campo «vacío»). */
    const val CHAR = '\u00A0'

 /** Texto con selección y composición del IME (-1 = sin composición). */
    data class Field(
        val text: String,
        val selStart: Int,
        val selEnd: Int,
        val compStart: Int = -1,
        val compEnd: Int = -1,
    )

 /** Lo que queda tras un cambio del IME: el valor local (sin centinela) y si fue Retroceso al shell. */
    data class Change(val local: Field, val backspace: Boolean)

 /** Valor local → valor del campo: centinela delante y todo desplazado una posición. */
    fun wrap(local: Field): Field {
        val n = local.text.length
        fun shift(o: Int) = o.coerceIn(0, n) + 1
        val hasComp = local.compStart in 0..n && local.compEnd in 0..n && local.compStart < local.compEnd
        return Field(
            text = CHAR + local.text,
            selStart = shift(local.selStart),
            selEnd = shift(local.selEnd),
            compStart = if (hasComp) shift(local.compStart) else -1,
            compEnd = if (hasComp) shift(local.compEnd) else -1,
        )
    }

 /**
 * Valor del campo tras un cambio → valor local. [previousLocal] = texto local antes del cambio.
 * Es Retroceso al shell solo si se borró el centinela, la línea estaba vacía y sigue vacía.
 */
    fun unwrap(field: Field, previousLocal: String): Change {
        val idx = field.text.indexOf(CHAR)
        if (idx < 0) {
            val backspace = previousLocal.isEmpty() && field.text.isEmpty()
            return Change(normalize(field), backspace)
        }
        val text = field.text.removeRange(idx, idx + 1)
 // Las posiciones tras el centinela retroceden una; las de delante (o sobre él) se quedan.
        fun map(o: Int) = if (o > idx) o - 1 else o
        val local = Field(
            text = text,
            selStart = map(field.selStart),
            selEnd = map(field.selEnd),
            compStart = if (field.compStart < 0) -1 else map(field.compStart),
            compEnd = if (field.compEnd < 0) -1 else map(field.compEnd),
        )
        return Change(normalize(local), backspace = false)
    }

 /** Posición en el campo (con centinela) → posición visible. Sin centinela delante, igual. */
    fun visibleOffset(fieldOffset: Int, fieldText: CharSequence): Int =
        if (fieldText.startsWith(CHAR)) {
            (fieldOffset - 1).coerceIn(0, fieldText.length - 1)
        } else {
            fieldOffset.coerceIn(0, fieldText.length)
        }

 /** Posición visible → posición en el campo: nunca delante del centinela. */
    fun fieldOffset(visibleOffset: Int, fieldText: CharSequence): Int =
        if (fieldText.startsWith(CHAR)) {
            (visibleOffset + 1).coerceIn(1, fieldText.length)
        } else {
            visibleOffset.coerceIn(0, fieldText.length)
        }

    private fun normalize(f: Field): Field {
        val n = f.text.length
        val s = f.selStart.coerceIn(0, n)
        val e = f.selEnd.coerceIn(0, n)
        val cs = f.compStart
        val ce = f.compEnd
        val comp = cs in 0..n && ce in 0..n && cs < ce
        return Field(f.text, s, e, if (comp) cs else -1, if (comp) ce else -1)
    }
}
