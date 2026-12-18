/*
 * Terminal Launcher
 * Copyright (C) 2026 Terminal Launcher contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.cyberdi3go.penguinshell.core

/**
 * política de «pegado al fondo» del historial. Lógica pura (se prueba en JVM).
 *
 * Causa del bug: `scrollToEnd` se lanzaba desde efectos que corren tras la composición y antes del layout
 * del mismo fotograma, y calculaba el desbordamiento con el viewport anterior. Al desbloquear el móvil
 * cambian el teclado, la barra de navegación y el hueco inferior durante varios fotogramas; el viewport
 * se achicaba después del último `scrollToEnd` y nadie volvía a anclar la vista: la última línea
 * quedaba partida encima del prompt. Ahora se observa el layout real ([Snapshot]) y se re-ancla.
 */
object BottomPin {
    const val TOLERANCE_PX = 1

    data class Snapshot(
        val total: Int,
        val lastVisibleIndex: Int,
        val lastOffset: Int,
        val lastSize: Int,
        val viewportEnd: Int,
        val scrolling: Boolean,
        val canScrollBackward: Boolean,
    )

 /** Píxeles que el último elemento se sale por abajo (>0: línea cortada; <0: hueco bajo ella). */
    fun overflow(s: Snapshot): Int = s.lastOffset + s.lastSize - s.viewportEnd

 /** ¿Hay que volver a anclar? Solo si se seguía el final y el usuario no está desplazando. */
    fun needsPin(following: Boolean, fullScreen: Boolean, s: Snapshot): Boolean {
        if (!following || fullScreen || s.scrolling || s.total <= 0) return false
        if (s.lastVisibleIndex < s.total - 1) return true
        val o = overflow(s)
        return o > TOLERANCE_PX || (o < -TOLERANCE_PX && s.canScrollBackward)
    }
}
