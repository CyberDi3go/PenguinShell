/*
 * Terminal Launcher
 * Copyright (C) 2026 Terminal Launcher contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.cyberdi3go.penguinshell.ui.components

import io.github.cyberdi3go.penguinshell.ui.components.HorizontalSwipePolicy.Action
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * derecha = autocompletar e izquierda = borrar en CUALQUIER punto de la zona (centro de la
 * salida, esquina inferior derecha, sobre la línea), con y sin teclado, vertical y horizontal.
 * `horizontalLineSwipes` usa EXACTAMENTE estas funciones (startAllowed + Tracker), así que la política
 * probada aquí es la del modificador real.
 */
class R28GestureTest {
    private val slop = 8f
    private val threshold = 120f
    private val corner = 96f
    private val edge = 48f

    private fun allowed(x: Int, y: Int, w: Int) =
        HorizontalSwipePolicy.startAllowed(x.toFloat(), y.toFloat(), w.toFloat(), edge, edge, corner)

 /** Un deslizamiento de [dx],[dy] px en [steps] pasos iguales; devuelve las acciones disparadas. */
    private fun drag(dx: Float, dy: Float, steps: Int = 10): Pair<List<Action>, Boolean> {
        val t = HorizontalSwipePolicy.Tracker(slop, threshold)
        val acts = (1..steps).map { t.onMove(dx / steps, dy / steps) }.filter { it != Action.NONE }
        return acts to t.claimed
    }

    @Test fun derechaAutocompletaYIzquierdaBorraUnaSolaVez() {
        assertEquals(listOf(Action.ACCEPT) to true, drag(300f, 10f))
        assertEquals(listOf(Action.DELETE) to true, drag(-300f, -10f))
 // Un gesto largo no repite la acción.
        assertEquals(1, drag(900f, 0f, steps = 90).first.size)
    }

    @Test fun verticalNuncaSeReclama() {
        assertEquals(emptyList<Action>() to false, drag(5f, 300f))
        assertEquals(emptyList<Action>() to false, drag(-20f, -300f))
        assertEquals(emptyList<Action>() to false, drag(0f, 40f))
    }

    @Test fun diagonalSinEjeClaroNoDispara() {
 // 45°: ni 1,5× horizontal; el vertical se lo queda el historial/scroll.
        assertEquals(emptyList<Action>() to false, drag(200f, 200f))
    }

    @Test fun pequenoMovimientoOTocarNoReclamaNiDispara() {
        assertEquals(emptyList<Action>() to false, drag(6f, 2f))
 // Pasa el umbral de arrastre pero no el de acción: reclama (la lista no se mueve) sin disparar.
        assertEquals(emptyList<Action>() to true, drag(60f, 0f))
    }

    @Test fun conElDedoAlReves() {
 // Empieza a la derecha y vuelve: gana el desplazamiento neto al pasar el umbral.
        val t = HorizontalSwipePolicy.Tracker(slop, threshold)
        var a = Action.NONE
        for (i in 0 until 5) a = t.onMove(10f, 0f)
        for (i in 0 until 30) { val r = t.onMove(-10f, 0f); if (r != Action.NONE) a = r }
        assertEquals(Action.DELETE, a)
    }

    @Test fun geometriaVerticalYHorizontalConYSinTeclado() {
        data class Dev(val w: Int, val h: Int)
        for (dev in listOf(Dev(1080, 2340), Dev(2340, 1080))) {
            for (ime in listOf(0, if (dev.w > dev.h) 420 else 900)) {
                val z = GestureZone.bounds(dev.w, dev.h, sidePadding = 0, ime = ime, extraKeys = if (ime > 0) 120 else 0, bottomGap = 144)
                assertTrue("zona no vacía ${dev}/$ime", z.width > 0 && z.height > 0)
 // Centro de la salida.
                val (cx, cy) = z.center()
                assertTrue(z.contains(cx, cy)); assertTrue("centro ${dev}/$ime", allowed(cx, cy, z.width))
 // Esquina inferior derecha, justo dentro de las franjas del sistema.
                val bx = z.width - edge.toInt() - 1
                val by = z.height - 1
                assertTrue(z.contains(bx, by)); assertTrue("abajo-derecha ${dev}/$ime", allowed(bx, by, z.width))
 // Abajo a la izquierda y sobre la línea (último tramo) también.
                assertTrue(allowed(edge.toInt() + 1, by, z.width))
                assertTrue(allowed(cx, z.height - 30, z.width))
 // Arriba a la izquierda y a mitad de la mitad derecha (la zona de «solo historial»).
                assertTrue(allowed(edge.toInt() + 1, 1, z.width))
                assertTrue(allowed(z.width * 3 / 4, cy, z.width))
            }
        }
    }

    @Test fun respetaGestoAtrasDelSistemaYEsquinaDePanico() {
        assertFalse(allowed(10, 800, 1080))          // borde izquierdo: «atrás» del sistema
        assertFalse(allowed(1075, 800, 1080))        // borde derecho
        assertFalse(allowed(1000, 50, 1080))         // esquina de pánico arriba a la derecha
        assertTrue(allowed(1000, 200, 1080))         // justo debajo de la esquina
        assertTrue(allowed(900, 50, 1080))           // arriba pero fuera de la esquina
        assertFalse(HorizontalSwipePolicy.startAllowed(5f, 5f, 0f, 0f, 0f, 0f))
    }
}
