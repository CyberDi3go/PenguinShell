// SPDX-License-Identifier: GPL-3.0-or-later
package org.nivoshell.penguinshell.ui.settings

import org.junit.Assert.*
import org.junit.Test
import org.nivoshell.penguinshell.core.AppMatcher.App

class VisibleAppIndexTest {
    private val camera = App("Cámara", "local.camera")
    private val files = App("Archivos", "local.files")
    private val notes = App("Notas", "local.notes")
    private val other = App("Notas", "other.notes")
    private val catalog = VisibleAppIndex(listOf(camera, files, notes, other))

    @Test fun favoritesArePinnedOnceWithoutChangingTheRestOfTheOrder() {
        val keys = listOf("other.notes", "oculta", "Archivos", "local.files")
        assertEquals(listOf(other, files, camera, notes), catalog.favoritesFirst("", keys))
        assertEquals(listOf(other, notes), catalog.favoritesFirst("nota", keys))
        assertEquals(listOf(camera), catalog.favoritesFirst("camara", keys))
    }

    @Test fun favoriteNamesCannotRevealHiddenOrAmbiguousApps() {
        assertTrue(catalog.duplicate(notes))
        assertTrue(catalog.duplicate(other))
        assertFalse(catalog.duplicate(files))
        assertNull(catalog.favorite("notas"))
        assertNull(catalog.favorite("hidden.package"))
        assertNull(catalog.forEnter("hidden.package"))
        assertEquals(notes, catalog.favorite("local.notes"))
        assertEquals(files, catalog.favorite("ARCHIVOS"))
    }

    @Test fun enterOnlyOpensAnUnambiguousResult() {
        assertEquals(camera, catalog.forEnter(" CAMARA "))
        assertEquals(camera, catalog.forEnter("cám"))
        assertEquals(other, catalog.forEnter("other.notes"))
        assertNull(catalog.forEnter("notas"))
        assertNull(catalog.forEnter("a"))
        assertNull(catalog.forEnter("inexistente"))
        val similar = VisibleAppIndex(listOf(camera, App("Camara", "other.camera")))
        assertTrue(similar.duplicate(camera))
        assertNull(similar.forEnter("cámara"))
    }

    @Test fun enterDoesNotOpenFromBlankOrCommandLikeInputEvenWithOneApp() {
        val one = VisibleAppIndex(listOf(camera))
        for (text in listOf("", "   ", ".", "Cámara\n", "camara; exit", "camara | sh", "camara && otra")) {
            assertNull(text, one.forEnter(text))
        }
        assertNull(VisibleAppIndex(emptyList()).forEnter("Cámara"))
    }

    @Test fun keyboardSelectionUsesTheExactPackageEvenAfterReordering() {
        val rows = catalog.favoritesFirst("nota", listOf(other.packageName))
        val first = SearchChoice.move("Nota", rows, null, down = true)!!
        assertEquals(other, first.resolve("Nota", catalog.apps))
        assertNull(first.resolve("Notas", catalog.apps))
        assertNull(first.resolve("Nota", listOf(notes)))
        val second = SearchChoice.move("Nota", rows, first, down = true)!!
        assertEquals(notes, second.resolve("Nota", rows))
        assertEquals(second, SearchChoice.move("Nota", rows, second, down = true))
        assertEquals(first, SearchChoice.move("Nota", rows, second, down = false))
    }

    @Test fun upStartsAtLastResultAndEditingDiscardsTheOldPosition() {
        assertNull(SearchChoice.move("a", emptyList(), null, true))
        val last = SearchChoice.move("", catalog.apps, null, down = false)!!
        assertEquals(other, last.resolve("", catalog.apps))
        val next = SearchChoice.move("Cám", listOf(camera), last, down = true)!!
        assertEquals(camera, next.resolve("Cám", listOf(camera)))
        assertNull(last.resolve("Cám", catalog.apps))
    }
}
