/*
 * Terminal Launcher
 * Copyright (C) 2026 Terminal Launcher contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package org.nivoshell.penguinshell.core

/**
 * mantener UN dedo quieto ~2,8 s en cualquier punto de la terminal limpia la pantalla (como `clear`).
 * Sin indicador visual. La pulsación larga de siempre (copiar una línea de salida, pegar en la línea de órdenes) pasa a hacerse AL
 * SOLTAR si se suelta entre su umbral y [CLEAR_MS]; pasado [CLEAR_MS] se limpia y no se copia ni se pega.
 * No hace nada en pantalla completa (nano, vim, less), con dos dedos, al pellizcar ni al desplazar.
 */
object HoldClear {
    const val CLEAR_MS = 2800L

    enum class Release { NONE, LONG_PRESS }

    fun enabled(altScreen: Boolean): Boolean = !altScreen

 /** Se dispara al llegar a [CLEAR_MS] con un solo dedo y sin moverse más allá del touchSlop. */
    fun shouldFire(elapsedMs: Long, multi: Boolean, moved: Boolean, altScreen: Boolean): Boolean =
        enabled(altScreen) && !multi && !moved && elapsedMs >= CLEAR_MS

 /** Qué hacer al soltar tras [elapsedMs] (la pulsación larga empezó en [longMs]). */
    fun onRelease(elapsedMs: Long, longMs: Long, longPressEnabled: Boolean, multi: Boolean, moved: Boolean): Release =
        if (longPressEnabled && !multi && !moved && elapsedMs >= longMs && elapsedMs < CLEAR_MS) Release.LONG_PRESS else Release.NONE

 /**
 * resultado de la fase armada (sin indicador visual ). Un cancel (teclado, giro,
 * ACTION_CANCEL, o que `pointerInput` se recomponga) no es un soltar: no copia, no pega y no limpia.
 */
    enum class ArmedEnd { CLEAR, LONG_PRESS, NONE }

    fun armedEnd(timeout: Boolean, releasedCleanly: Boolean, longPressEnabled: Boolean): ArmedEnd = when {
        timeout -> ArmedEnd.CLEAR
        releasedCleanly && longPressEnabled -> ArmedEnd.LONG_PRESS
        else -> ArmedEnd.NONE
    }

 /** [android.view.MotionEvent.ACTION_CANCEL] (3). Un cancel no es un soltar. */
    const val MOTION_CANCEL = 3
    fun isCancelAction(actionMasked: Int?): Boolean = actionMasked == MOTION_CANCEL
}


/**
 * paneles y ajustes: fundido con una escala mínima (solo capa). Con `set anim off`, al instante.
 */
object PanelFx {
    const val ENTER_MS = 240
    const val EXIT_MS = 160
    const val ENTER_SCALE = 0.97f
    const val EXIT_SCALE = 0.985f

    fun enterMs(anim: Boolean): Int = if (anim) ENTER_MS else 0
    fun exitMs(anim: Boolean): Int = if (anim) EXIT_MS else 0
}

/**
 * fundido cruzado al cambiar de tema: el fondo pasa del color viejo al nuevo y el contenido emerge
 * de él (velo del fondo que se desvanece). Curva estándar enfatizada; sin animar con `set anim off`.
 */
object ThemeFx {
    const val FADE_MS = 280
    const val VEIL_MS = 320
    const val VEIL_START = 0.9f
    val EASING = androidx.compose.animation.core.CubicBezierEasing(0.2f, 0f, 0f, 1f)
}
