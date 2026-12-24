// SPDX-License-Identifier: GPL-3.0-or-later
package org.nivoshell.penguinshell.ui.settings

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class StudioControlSearchTest {
    private fun find(q: String, full: Boolean = true) = StudioSearch.results(q, full, DesktopShortcut.find(q))

    @Test fun normalizesWordsAndShowsTheMatchingControl() {
        for ((query, label) in listOf(
            " LETRA   tamañ " to "Tamaño de letra", "líneas guard" to "Líneas guardadas",
            "color prompt" to "Color del prompt", "control" to "Indicador de Ctrl",
            "ordenar favoritas" to "Ordenar favoritas", "colores personalizar" to "Personalizar colores",
            "foto eliminar" to "Eliminar foto guardada", "zip exportar" to "Exportar carpeta ZIP",
            "restaurar copia" to "Copia de seguridad"
        )) assertEquals(query, label, find(query).single().detail)
    }

    @Test fun preservesOrderAndNeverDuplicatesDestinations() {
        for (full in listOf(true, false)) {
            assertEquals(StudioPage.destinations("", full, null), find("", full).map { it.page })
            // Its color is with the other looks and its text with the terminal.
            assertEquals(listOf(StudioPage.Look, StudioPage.Type), find("prompt", full).map { it.page })
            assertEquals(listOf(StudioPage.Linux).filter { full }, find("zip exportar", full).map { it.page })
        }
    }

    @Test fun galleryAndMobileBlurLeadToTheirOwnCard() {
        for (q in listOf("galería", "foto móvil", "wallpaper", "blur móvil", "desenfoque móvil")) {
            assertEquals(StudioSection.Wallpaper, find(q).single().section)
            assertTrue(find(q, full = false).isEmpty())
        }
        // The play edition has no touch home, so its photo is the one of the terminal.
        assertEquals(StudioSection.Background, find("foto eliminar", full = false).single().section)
        assertEquals(StudioSection.Background, find("fondo de terminal").single().section)
        assertEquals(StudioSection.Exchange, find("guardar en android").single().section)
    }

    @Test fun motionLightSearch() {
        for (q in listOf("estela", "luz en movimiento", "iluminación iconos")) {
            assertEquals("Luz en movimiento", find(q).single().detail)
            assertTrue(find(q, full = false).isEmpty())
        }
    }

    @Test fun terminalAndIconFeedbackHaveIndependentControls() {
        assertEquals(listOf("Vibración al chocar", "Vibración breve"), find("vibración").map { it.detail })
        assertEquals(listOf("Vibración breve"), find("vibración", full = false).map { it.detail })
    }

    @Test fun broadNamesRetainTheCategorySummary() {
        for (q in listOf("Terminal", "Linux", "Debian", "XFCE", "cerrar xfce")) {
            val result = find(q).single()
            assertEquals(q, result.page.detail, result.detail)
        }
    }

    @Test fun phrasesNeverSpanControlsAndDontTriggerCommands() {
        for (q in listOf("usuario ctrl", "color historial", "xfce; exit", "terminal de cristal"))
            assertTrue(q, find(q).isEmpty())
    }
}
