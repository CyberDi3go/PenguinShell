// SPDX-License-Identifier: GPL-3.0-or-later
package org.nivoshell.penguinshell.ui.settings

import org.junit.Assert.*
import org.junit.Test
import org.nivoshell.penguinshell.core.AppMatcher.App

class MobileSuggestionsTest {
    private val camera = App("Cámara", "local.camera")
    private val pro = App("Cámara Pro", "local.camera.pro")
    private val photo = App("Foto Cámara", "local.photo")
    private val messenger = App("WhatsApp", "com.whatsapp")
    private val store = App("Google Play Store", "com.android.vending")
    private val music = App("YouTube Music", "com.google.android.apps.youtube.music")
    private val mail = App("Correo", "app.mail")
    private val work = App("Correo", "app.mail@12")
    private val inbox = App("Entrada", "app.mail/app.mail.Inbox@12")
    private val apps = listOf(store, music, photo, pro, messenger, camera, mail, work, inbox)
    private val index = VisibleAppIndex(apps)
    private val model = index.suggestions

    @Test fun anUpdatedCatalogDropsOldPredictionsEvenIfThePinRemains() {
        assertSame(model, index.suggestions)
        val changed = VisibleAppIndex(apps - messenger)
        assertNotSame(model, changed.suggestions)
        assertTrue(changed.suggestions.ranked(listOf(messenger), "whatsapp").isEmpty())
        assertFalse(changed.suggestions.ranked(listOf(messenger), "").contains(messenger))
    }

    @Test fun emptyKeepsOrderedVisibleFavoritesThenCatalogOrder() {
        val stale = App("Nombre anterior", camera.packageName)
        val hidden = App("Oculta", "private.hidden")
        val favorites = listOf(hidden, messenger, stale, messenger, work)
        val expected = listOf(messenger, camera, work, store, music, photo)
        assertEquals(expected, model.ranked(favorites, ""))
        assertEquals(expected, MobileSuggestions.ranked(index, favorites, "   "))
        assertTrue(model.ranked(favorites, "oculta").isEmpty())
        assertTrue(model.ranked(favorites, "private.hidden").isEmpty())
        assertTrue(model.ranked(favorites, "anterior").isEmpty())
    }

    @Test fun exactThenPrefixThenWordEvenAgainstFavorites() {
        val pins = listOf(photo, pro)
        for (q in listOf("camara", "  CÁMARA  ", "ca\u0301mara")) {
            assertEquals(q, listOf(camera, pro, photo), model.ranked(pins, q))
        }
        assertEquals(listOf(pro, camera, photo), model.ranked(pins, "cam"))
        assertEquals(listOf(pro), model.ranked(pins, "camara pro"))
    }

    @Test fun splitsWordsAndCamelCaseAndSupportsReorderedWordPrefixes() {
        val examples = mapOf(
            "GPS" to store, "Play sto" to store, "st pl goo" to store,
            "ytm" to music, "tub mu" to music, "mu you" to music, "YouTubeMusic" to music,
            "WA" to messenger, "wtsp" to messenger, "tsap" to messenger
        )
        for ((query, expected) in examples) {
            assertEquals(query, expected, model.ranked(emptyList(), query).firstOrNull())
        }
        assertTrue(model.ranked(emptyList(), "sto sto").isEmpty())
    }

    @Test fun typoSuggestionsCoverCommonMobileErrorsButDoNotOvermatchShortQueries() {
        for (q in listOf("camra", "cammara", "camraa", "camora", "cma")) {
            assertTrue(q, camera in model.ranked(emptyList(), q))
        }
        assertTrue(messenger in model.ranked(emptyList(), "whtsapp"))
        assertTrue(store in model.ranked(emptyList(), "sotre"))
        assertFalse(camera in model.ranked(emptyList(), "cx"))
        assertTrue(model.ranked(emptyList(), "zxqv9z").isEmpty())
    }

    @Test fun packageFragmentsAndWorkActivitiesStaySeparate() {
        assertEquals(listOf(store), model.ranked(emptyList(), "vending"))
        assertEquals(listOf(store), model.ranked(emptyList(), "COM.ANDROID.VEN"))
        assertEquals(listOf(work), model.ranked(emptyList(), "app.mail@12"))
        assertEquals(listOf(inbox), model.ranked(emptyList(), "app.mail/app.mail.Inbox@12"))
        assertEquals(listOf(inbox, work), model.ranked(listOf(inbox), "@12"))
        assertEquals(listOf(mail, work, inbox), model.ranked(listOf(work), "app.mail"))
        assertTrue(model.ranked(emptyList(), "com.whatsapx").isEmpty())
    }

    @Test fun tiesFollowPinnedOrderThenExistingOrderWithoutMergingProfiles() {
        assertEquals(listOf(mail, work), model.ranked(emptyList(), "correo"))
        assertEquals(listOf(work, mail), model.ranked(listOf(work, work), "correo"))
        val changed = VisibleAppIndex(listOf(mail, mail, inbox))
        assertEquals(listOf(mail), MobileSuggestions.ranked(changed, listOf(work), "correo"))
        assertTrue(MobileSuggestions.ranked(changed, listOf(work), "app.mail@12").isEmpty())
    }

    @Test fun limitsAndEmptyCatalogCannotYieldUnexpectedRows() {
        assertTrue(model.ranked(emptyList(), "", -1).isEmpty())
        assertTrue(model.ranked(emptyList(), "", 0).isEmpty())
        assertEquals(apps, model.ranked(emptyList(), "", Int.MAX_VALUE))
        assertEquals(listOf(camera), model.ranked(listOf(photo), "camara", 1))
        assertTrue(MobileSuggestions.ranked(VisibleAppIndex(emptyList()), apps, "").isEmpty())
        for (bad in listOf(".", "---", "$", "a".repeat(257), "Cámara\n", "\u0000", "\u0301")) {
            assertTrue(bad, model.ranked(apps, bad).isEmpty())
        }
    }

    @Test fun topRowsAreStableAcrossQueriesAndLimitsForLargeCatalogs() {
        val many = (0 until 500).map { App("Galería $it", "example.gallery$it") } + apps
        val large = MobileSuggestions(VisibleAppIndex(many))
        val pins = listOf(many[488], many[30], store, messenger)
        for (q in listOf("", "g", "gal", "galeria 3", "499", "galreia", "google", "youtube", "wa")) {
            val all = large.ranked(pins, q, many.size)
            for (limit in listOf(1, 2, 6, 9)) assertEquals(q, all.take(limit), large.ranked(pins, q, limit))
        }
        assertEquals(listOf(many[499]), large.ranked(pins, "galería 499", 1))
    }
}
