// SPDX-License-Identifier: GPL-3.0-or-later
package org.nivoshell.penguinshell.ui.settings

import org.junit.Assert.*
import org.junit.Test
import org.nivoshell.penguinshell.core.AppMatcher.App

class StudioPolishTest {
    private fun search(q: String, full: Boolean = true) = StudioSearch.results(q, full, DesktopShortcut.find(q))

    @Test fun matchingCardsAreBoundToTheirOwnPages() {
        for ((text, section) in listOf(
            "tamaño letra" to StudioSection.Reading,
            "vibracion breve" to StudioSection.Display,
            "usuario equipo" to StudioSection.Identity,
            "fijar tema" to StudioSection.Themes,
            "personalizar colores" to StudioSection.Custom,
            "color acento" to StudioSection.Menus,
            "velocidad CRT" to StudioSection.Crt,
            "foto eliminar" to StudioSection.Background,
            "reposo" to StudioSection.Session,
            "ZIP exportar" to StudioSection.Files,
            "restaurar copia" to StudioSection.Backup,
            "ordenar favoritas" to StudioSection.Favorites,
            "recientes" to StudioSection.Order
        )) {
            val result = search(text).single()
            assertEquals(text, section, result.section)
            assertEquals(text, section.page, result.page)
        }
    }

    @Test fun generalSearchDoesNotJumpAndLiteOmitsLinuxCards() {
        for (q in listOf("Linux", "Xfce", "Terminal", "Apariencia", "Aplicaciones")) {
            assertNull(q, search(q).single().section)
        }
        // Both backgrounds share one tab, so the first match already shows the two.
        assertEquals(listOf(StudioSection.Themes), search("Temas").map { it.section })
        assertEquals(StudioSection.Wallpaper, search("Fondo").first { it.page == StudioPage.Look }.section)
        assertEquals(listOf(StudioSection.Background), search("Fondo", full = false).map { it.section })
        for (q in listOf("ZIP exportar", "tar.gz", "carpeta personal", "reposo", "backup"))
            assertTrue(q, search(q, full = false).isEmpty())
    }

    @Test fun enterOnlyNavigatesToAnUnambiguousSetting() {
        val zip = search("zip")
        assertEquals(StudioSection.Files, StudioSearch.forEnter("zip", zip, true, false)?.section)
        assertNull(StudioSearch.forEnter("zip", zip, false, false))
        assertNull(StudioSearch.forEnter("zip", zip, true, true))
        assertNull(StudioSearch.forEnter("lineas", search("lineas"), true, false))
        assertNull(StudioSearch.forEnter("zzz", emptyList(), true, false))
        for (q in listOf("  ", "z", "z.", "zip\n", "zip; exit", "zip | sh"))
            assertNull(q, StudioSearch.forEnter(q, zip, true, false))
    }

    @Test fun aPendingEditNeverOpensThePreviousSettingsResult() {
        val query = "zip exportar"
        val result = requireNotNull(StudioSearch.forEnter(query, search(query), true, false))
        val destination = StudioSearch.Destination(query, result)
        assertEquals(StudioSection.Files, destination.resolve(query)?.section)
        assertNull(destination.resolve(""))
        assertNull(destination.resolve("zip exporta"))
        assertNull(destination.resolve("backup"))
        assertNull(destination.resolve("zip exportar;"))
        assertNull(StudioSearch.forEnter(query, search(query), false, false))
        assertNull(StudioSearch.forEnter(query, search(query), true, true))
    }

    @Test fun compactLayoutsRespondToTheWindowAndFontSize() {
        assertTrue(StudioLayout.compactSearch(720f, 340f, 1f))
        assertTrue(StudioLayout.compactSearch(320f, 335f, 1.5f))
        assertFalse(StudioLayout.compactSearch(360f, 640f, 1f))
        assertTrue(StudioLayout.compactDialog(280f, 1.5f))
        assertFalse(StudioLayout.compactDialog(360f, 1f))
        assertTrue(StudioLayout.iconDone(270f, 1f, back = true))
        assertFalse(StudioLayout.iconDone(270f, 1f, back = false))
        assertFalse(StudioLayout.showInitial(240f, 1f))
        assertFalse(StudioLayout.showInitial(480f, 2f))
        assertTrue(StudioLayout.showInitial(320f, 1f))
        assertTrue(StudioLayout.stackedFavorite(320f, 1.6f))
        assertFalse(StudioLayout.stackedFavorite(320f, 1f))
    }

    @Test fun longNamesAcceptWordPrefixesButRequireExplicitSelection() {
        val maps = App("Mapas de la región", "local.maps")
        val local = App("Mapas de la ciudad", "local.city")
        val index = VisibleAppIndex(listOf(maps, local))
        assertEquals(listOf(maps), index.matching("reg   map"))
        assertEquals(listOf(maps, local), index.matching("map de"))
        assertEquals(listOf(local), index.matching("local.city"))
        assertTrue(index.matching("reg | map").isEmpty())
        assertNull(index.forEnter("reg map"))
        assertEquals(maps, index.forEnter("REGIÓN"))
    }

    @Test fun pinningChoosesAnUnambiguousKeyAndNeverLosesUnrelatedFavorites() {
        val camera = App("Cámara", "local.camera")
        val invalid = App("Todo & notas", "local.todo")
        val collision = App("local.camera", "local.other")
        val catalog = VisibleAppIndex(listOf(camera, invalid, collision))
        assertEquals("Cámara", catalog.pinKey(camera, emptyList()))
        assertEquals("local.todo", catalog.pinKey(invalid, emptyList()))
        assertEquals("local.other", catalog.pinKey(collision, emptyList()))
        val pinned = listOf("Cámara", "local.camera", "local.todo")
        assertEquals(listOf("local.todo"), catalog.toggle(camera, pinned))
        val atLimit = List(FavoriteValidator.MAX_COUNT) { "app $it" }
        assertEquals(atLimit, catalog.toggle(camera, atLimit))
    }

    @Test fun namesakesRemainIndependentlySelectable() {
        val a = App("Correo", "mail.work")
        val b = App("Correo", "mail.personal")
        val catalog = VisibleAppIndex(listOf(a, b))
        val first = catalog.toggle(b, emptyList())
        val both = catalog.toggle(a, first)
        assertEquals(listOf(b, a), catalog.favorites(both))
        assertEquals(first, catalog.toggle(a, both))
        assertNull(catalog.favorite("Correo"))
        assertNull(catalog.forEnter("Correo"))
    }
}
