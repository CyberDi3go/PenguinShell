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
            listOf(StudioPage.Mobile, StudioPage.Apps, StudioPage.Documents, StudioPage.Type,
                StudioPage.Look, StudioPage.Wall, StudioPage.Linux, StudioPage.Profiles),
            find("")
        )
        assertEquals(listOf(StudioPage.Apps, StudioPage.Type, StudioPage.Look, StudioPage.Wall, StudioPage.Profiles),
            find("", false))
        // Every destination belongs to exactly one group on the landing page.
        assertEquals(find("").sorted(), StudioPage.groups.flatMap { it.second }.sorted())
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
            "rotacion automatica" to StudioSection.Display,
            "GIRO" to StudioSection.Display,
            "barra de estado de Android" to StudioSection.Display,
            "barra superior" to StudioSection.Display,
            "barra inferior" to StudioSection.Display,
            "barra de navegación de Android" to StudioSection.Display,
            "barra de notificaciones" to StudioSection.Display,
            "status bar" to StudioSection.Display,
            "bajo consumo" to StudioSection.Motion,
            "ahorro de bateria" to StudioSection.Motion
        )) {
            val result = StudioSearch.results(query, full = true, desktop = null).single()
            assertEquals(query, StudioPage.Mobile, result.page)
            assertEquals(query, section, result.section)
            assertTrue(query, StudioSearch.results(query, full = false, desktop = null).isEmpty())
        }
    }

    @Test fun profilesAndTheSettingsFileAreFoundWithoutHidingTheDebianBackup() {
        for ((query, section) in listOf(
            "cambiar perfil" to StudioSection.Profiles, "exportar ajustes" to StudioSection.SettingsFile,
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
            assertEquals(q, StudioPage.Documents, StudioSearch.forEnter(q, rows, true, false)?.page)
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
        for (q in listOf("  Animaciones ", "LÍNEAS CRT", "blur", "Foto", "Aurora")) {
            assertEquals(q, listOf(StudioPage.Wall), find(q))
        }
        for (q in listOf("tamano", "identidad", "prompt", "gestos", "teclado")) {
            assertEquals(q, listOf(StudioPage.Type), find(q))
        }
        assertEquals(listOf(StudioPage.Apps), find("favoritas"))
        assertEquals(listOf(StudioPage.Look), find("paleta"))
    }
}
