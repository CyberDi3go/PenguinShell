/*
 * Terminal Launcher
 * Copyright (C) 2026 Terminal Launcher contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.cyberdi3go.penguinshell.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** cancel del hold no deja el anillo ni copia/pega; anillo oculto con `set anim off`; help start. */
class R32CoreTest {

    @Test fun unCancelNoCopiaNiPegaNiLimpia() {
 // pointerInput cancelado, ACTION_CANCEL, 2 dedos o movimiento: no es un soltar.
        assertEquals(
            HoldClear.ArmedEnd.NONE,
            HoldClear.armedEnd(timeout = false, releasedCleanly = false, longPressEnabled = true),
        )
 // Tiempo cumplido: limpia (solo si el gesto llegó al umbral, no si se canceló).
        assertEquals(
            HoldClear.ArmedEnd.CLEAR,
            HoldClear.armedEnd(timeout = true, releasedCleanly = false, longPressEnabled = true),
        )
 // Soltar limpio entre el umbral largo y CLEAR_MS: copiar / pegar.
        assertEquals(
            HoldClear.ArmedEnd.LONG_PRESS,
            HoldClear.armedEnd(timeout = false, releasedCleanly = true, longPressEnabled = true),
        )
        assertEquals(
            HoldClear.ArmedEnd.NONE,
            HoldClear.armedEnd(timeout = false, releasedCleanly = true, longPressEnabled = false),
        )
        assertTrue(HoldClear.isCancelAction(android.view.MotionEvent.ACTION_CANCEL))
        assertFalse(HoldClear.isCancelAction(android.view.MotionEvent.ACTION_UP))
        assertFalse(HoldClear.isCancelAction(null))
    }

    @Test fun helpStartMencionaMantenerParaLimpiar() {
        val start = GestureHelp.start().joinToString("\n")
        assertTrue(start.contains("hold one finger still for about 3 s"))
        assertTrue(start.contains("clears the screen"))
    }
}
