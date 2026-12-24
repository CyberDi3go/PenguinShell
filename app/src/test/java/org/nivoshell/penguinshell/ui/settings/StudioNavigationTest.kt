// SPDX-License-Identifier: GPL-3.0-or-later
package org.nivoshell.penguinshell.ui.settings

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class StudioNavigationTest {
    private fun find(query: String, full: Boolean = true) =
        StudioPage.destinations(query, full, DesktopShortcut.find(query))

    @Test fun fullShowsMobileFirstAndPlayOnlyShowsAvailableCategories() {
        assertEquals(
            listOf(StudioPage.Look, StudioPage.Mobile, StudioPage.Type, StudioPage.Apps,
                StudioPage.Linux, StudioPage.General, StudioPage.Profiles),
            find("")
        )
        assertEquals(listOf(StudioPage.Look, StudioPage.Type, StudioPage.Apps, StudioPage.General, StudioPage.Profiles),
            find("", false))
        // Every control lives in exactly one tab, except on the pages that are a list.
        for (section in StudioSection.entries) {
            val tabs = StudioTab.entries.filter { section in it.sections }
            assertEquals(section.name, if (section.page.hasSearch) 0 else 1, tabs.size)
            tabs.forEach { assertEquals(section.page, it.page) }
        }
        assertEquals(listOf(StudioPage.Home, StudioPage.Apps), StudioPage.entries.filter { it.hasSearch })
    }

    @Test fun mobileQueriesLeadToTheRelevantCardOnlyOnFull() {
        for ((query, section) in listOf(
            "tamano iconos" to StudioSection.Icons,
            "iconos minimalistas" to StudioSection.Icons,
            "círculos" to StudioSection.Icons,
            "gravedad" to StudioSection.Motion,
            "reducir fps" to StudioSection.Motion,
            "botón búsqueda" to StudioSection.Gestures,
            "deslizar arriba" to StudioSection.Gestures,
            "doble toque" to StudioSection.Gestures,
            "mantener pulsado" to StudioSection.Gestures,
            "un solo color" to StudioSection.Icons,
            "paquete de iconos" to StudioSection.Icons,
            "deslizar abajo" to StudioSection.Gestures,
            "centro de notificaciones" to StudioSection.Gestures,
            "deslizar izquierda" to StudioSection.Gestures,
            "deslizar derecha" to StudioSection.Gestures,
            "widgets" to StudioSection.Widgets,
            "temperatura" to StudioSection.Widgets,
            "sensibilidad" to StudioSection.Motion,
            "sacudida" to StudioSection.Motion,
            "sensibilidad al agitar" to StudioSection.Motion,
            "agitación" to StudioSection.Motion,
            "intensidad movimiento" to StudioSection.Motion,
            "vibracion al chocar" to StudioSection.Motion,
            "háptica" to StudioSection.Motion,
            "choques" to StudioSection.Motion,
            "bordes" to StudioSection.Motion,
            "bajo consumo" to StudioSection.Motion,
            "ahorro de bateria" to StudioSection.Motion,
            "cajón con nombres" to StudioSection.Drawer,
            "letras para saltar" to StudioSection.Drawer,
            "reloj grande" to StudioSection.HomeScene,
            "sonido al chocar" to StudioSection.Motion,
            "movimiento vistoso" to StudioSection.Motion,
            "sombra" to StudioSection.Motion
        )) {
            val result = StudioSearch.results(query, full = true, desktop = null).single()
            assertEquals(query, section.page, result.page)
            assertEquals(query, section, result.section)
            assertTrue(query, StudioSearch.results(query, full = false, desktop = null).isEmpty())
        }
    }

    @Test fun screenOptionsShareOneTabAndPlayOnlySeesItsOwn() {
        fun section(q: String, full: Boolean) = StudioSearch.results(q, full, null).singleOrNull()?.section
        for (q in listOf("barra inferior", "barra de navegación de Android", "ocultar navegación"))
            for (full in listOf(true, false)) assertEquals(q, StudioSection.Display, section(q, full))
        for (q in listOf("rotacion automatica", "GIRO", "barra de estado de Android", "barra superior", "barra de notificaciones", "status bar")) {
            assertEquals(q, StudioSection.Display, section(q, true))
            assertTrue(q, section(q, false) != StudioSection.Display)
        }
    }

    @Test fun profilesAndTheSettingsFileAreFoundWithoutHidingTheDebianBackup() {
        for ((query, section) in listOf(
            "cambiar perfil" to StudioSection.Profiles, "horario" to StudioSection.Schedule, "turno" to StudioSection.Schedule, "exportar ajustes" to StudioSection.SettingsFile,
            "importar configuracion" to StudioSection.SettingsFile, "restablecer" to StudioSection.Reset,
            "valores de fabrica" to StudioSection.Reset
        )) for (full in listOf(true, false)) {
            val result = StudioSearch.results(query, full, null)
            assertEquals(query, section, result.single().section)
        }
    }

    @Test fun desktopManagementAlwaysResolvesToOneLinuxPageInFull() {
        for (q in listOf("cerrar xfce", "debian-ui status", "estado del escritorio", "Linux", "copias",
            "ZIP", "archivos de Linux", "documentos")) {
            assertEquals(q, listOf(StudioPage.Linux), find(q))
            assertTrue(q, find(q, full = false).isEmpty())
        }
    }

    @Test fun onlyAnExplicitChoiceCanDisplayPrivateRows() {
        assertEquals(AppGroup.All, AppGroup.from(null))
        assertEquals(AppGroup.All, AppGroup.from(StudioSection.Order))
        assertEquals(AppGroup.Favorites, AppGroup.from(StudioSection.Favorites))
        assertEquals(AppGroup.Hidden, AppGroup.from(StudioSection.Hidden))
        for (q in listOf("ocultas", "aplicaciones ocultas", "archivos", "intercambio", "importar de android")) {
            val result = StudioSearch.results(q, true, null)
            assertEquals(q, 1, result.size)
            assertEquals(q, null, StudioSearch.forEnter(q, result, appsReady = true, hasOtherResults = false))
        }
    }

    @Test fun directFileDestinationsStaySeparateFromBackupsAndLegacyTools() {
        for (q in listOf("hash", "sha256", "sha-256", "verificar", "integridad", "comparar archivos")) {
            val rows = StudioSearch.results(q, true, null)
            assertEquals(q, StudioSection.Verify, rows.single().section)
            assertEquals(q, StudioSection.Verify, StudioSearch.forEnter(q, rows, true, false)?.section)
            assertTrue(q, StudioSearch.results(q, false, null).isEmpty())
        }
        for (q in listOf("intercambio", "importar archivo", "exportar a android", "recibir archivos")) {
            assertEquals(q, StudioSection.Exchange, StudioSearch.results(q, true, null).single().section)
        }
        for (q in listOf("centro de trabajo", "panel", "cuaderno", "calculo", "buscar salida")) {
            assertTrue(q, StudioSearch.results(q, true, null).isEmpty())
            assertTrue(q, !StudioStart.matches(q))
        }
        assertEquals(StudioSection.Files, StudioSearch.results("exportar zip", true, null).single().section)
        assertEquals(StudioSection.Backup, StudioSearch.results("importar copia", true, null).single().section)
    }

    @Test fun staleControlsAndApplicationShortcutsAreNotSettings() {
        for (q in listOf("LibreOffice", "Writer", "batería", "cabecera", "reloj", "terminal de cristal", "atajos")) {
            assertTrue(q, find(q).isEmpty())
        }
    }

    @Test fun eachCustomizationHasASingleDestination() {
        // Everything about looks is on one page, whatever the mode.
        for (q in listOf("blur", "transparencia", "acento", "estilos", "aspecto", "temas", "fondos",
            "LÍNEAS CRT", "Foto", "Aurora", "paleta")) assertEquals(q, listOf(StudioPage.Look), find(q))
        for (q in listOf("tamano", "identidad", "prompt", "teclado")) assertEquals(q, listOf(StudioPage.Type), find(q))
        for (q in listOf("  Animaciones ", "rotación", "barras")) assertEquals(q, listOf(StudioPage.General), find(q))
        assertEquals(listOf(StudioPage.Apps), find("favoritas"))
    }
}
