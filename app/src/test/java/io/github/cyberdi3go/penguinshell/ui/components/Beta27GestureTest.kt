/*
 * Terminal Launcher
 * Copyright (C) 2026 Terminal Launcher contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.cyberdi3go.penguinshell.ui.components

import io.github.cyberdi3go.penguinshell.data.ConfigSchema
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * la zona de gestos llena el viewport (no el wrap del contenido) y el pellizco,
 * el scroll y el toque responden en el centro y en la esquina inferior derecha.
 */
class R27GestureTest {

    private fun assertInterior(z: GestureZone.Rect) {
        assertTrue("zona vacía: $z", z.width > 0 && z.height > 0)
        val (cx, cy) = z.center()
        val (rx, ry) = z.bottomRight()
        assertTrue("centro ($cx,$cy) fuera de ${z.width}x${z.height}", z.contains(cx, cy))
        assertTrue("esquina inf. dcha. ($rx,$ry) fuera de ${z.width}x${z.height}", z.contains(rx, ry))
        assertTrue("origen", z.contains(0, 0))
        assertFalse("más allá del borde derecho", z.contains(z.width, z.height / 2))
        assertFalse("más allá del borde inferior", z.contains(z.width / 2, z.height))
    }

    @Test fun zonaCubreElViewportVerticalYHorizontalConYSinTeclado() {
 // móvil grande aproximado, px; hueco inferior 48 dp ≈ 144 px a 3x; margen 4 dp ≈ 12 px.
        val portrait = GestureZone.bounds(screenW = 1440, screenH = 3088, sidePadding = 12, bottomGap = 144)
        assertEquals(1440 - 24, portrait.width)
        assertEquals(3088 - 144, portrait.height)
        assertEquals(portrait.width to portrait.height, (1440 - 24) to (3088 - 144))
        assertInterior(portrait)

        val landscape = GestureZone.bounds(screenW = 3088, screenH = 1440, sidePadding = 12, bottomGap = 144)
        assertEquals(3088 - 24, landscape.width)
        assertEquals(1440 - 144, landscape.height)
        assertInterior(landscape)

        val withIme = GestureZone.bounds(screenW = 1440, screenH = 3088, sidePadding = 12, ime = 1000, extraKeys = 120, bottomGap = 144)
 // teclado + teclas extra; el hueco de 144 queda bajo el IME (no se resta dos veces)
        assertEquals(1440 - 24, withIme.width)
        assertEquals(3088 - 1000 - 120, withIme.height)
        assertTrue(withIme.height < portrait.height)
        assertInterior(withIme)
    }

    @Test fun pellizcoScrollYToqueEnElCentroYEnLaEsquinaInferiorDerecha() {
        val z = GestureZone.bounds(screenW = 1440, screenH = 3088, sidePadding = 12, bottomGap = 144)
        for ((name, x, y) in listOf("centro" to z.center(), "esquina inf. dcha." to z.bottomRight()).map { (n, p) -> Triple(n, p.first, p.second) }) {
            assertTrue(name, z.contains(x, y))
            assertEquals(name, OutputPointerPolicy.Kind.PINCH, OutputPointerPolicy.decide(2, movedBeyondSlop = true, released = false, inHistoryHalf = false, listCanScrollInDirection = true))
            assertEquals(name, OutputPointerPolicy.Kind.SCROLL, OutputPointerPolicy.decide(1, movedBeyondSlop = true, released = false, inHistoryHalf = false, listCanScrollInDirection = true))
            assertEquals(name, OutputPointerPolicy.Kind.TAP, OutputPointerPolicy.decide(1, movedBeyondSlop = false, released = true, inHistoryHalf = false, listCanScrollInDirection = true))
        }
 // Un segundo dedo nunca se toma por toque (evita que clickable se coma el pellizco).
        assertEquals(OutputPointerPolicy.Kind.PINCH, OutputPointerPolicy.decide(2, movedBeyondSlop = false, released = true, inHistoryHalf = true, listCanScrollInDirection = true))
        assertEquals(OutputPointerPolicy.Kind.HISTORY, OutputPointerPolicy.decide(1, movedBeyondSlop = true, released = false, inHistoryHalf = true, listCanScrollInDirection = true))
 // El pellizco es exactamente 2 dedos (3 son el pánico; no se tratan como zoom ni como toque).
        assertEquals(OutputPointerPolicy.Kind.NONE, OutputPointerPolicy.decide(3, movedBeyondSlop = true, released = false, inHistoryHalf = false, listCanScrollInDirection = true))
    }

    @Test fun zoomRespetaLosMismosTopesQueSetFont() {
        assertEquals(ConfigSchema.MIN_FONT, FontZoom.MIN, 0f)
        assertEquals(ConfigSchema.MAX_FONT, FontZoom.MAX, 0f)
        assertEquals(18f, FontZoom.apply(15f, 1.2f), 0.01f)
        assertEquals(FontZoom.MAX, FontZoom.apply(20f, 2f), 0f)
        assertEquals(FontZoom.MIN, FontZoom.apply(12f, 0.5f), 0f)
        assertEquals(15f, FontZoom.apply(15f, 1f), 0f)
        assertEquals(15f, FontZoom.apply(15f, Float.NaN), 0f)
    }
}
