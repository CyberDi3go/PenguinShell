// SPDX-License-Identifier: GPL-3.0-or-later
package org.nivoshell.penguinshell.core

import org.junit.Assert.*
import org.junit.Test
import org.nivoshell.penguinshell.core.AppMatcher.App

class AppSearchRegressionTest {
    @Test fun cachedKeysAreBoundToOneLabelAndNeverAffectAppIdentity() {
        val old = App("Cámara", "camera.app")
        val work = old.copy(label = "Fotos (work)", packageName = "camera.app@7")
        assertEquals(0, AppMatcher.score("camara", old))
        assertEquals(old, old.copy())
        assertNotSame(old.search, work.search)
        assertEquals(0, AppMatcher.score("fotos work", work))
        assertEquals("camara", old.normalized)
        assertEquals("fotos (work)", work.normalized)
    }

    @Test fun oneQueryHandlesShortLongAndDuplicateLabelsInEitherOrder() {
        val names = listOf("💬", "Cámara", "Datos de cámara", "Ⅳ texto", "🎮", "Google Fotos",
            "A".repeat(90), "Editor de fotos", "Notes", "Notas", "Google Maps", "Fóto", "A\u0301")
        val apps = names.mapIndexed { i, name -> App(name, "org.app$i") }
        val queries = listOf("💬", "nota", "🎮", "fotos", "goggle", "gaogle maps", "cámar",
            "camzra", "edito", "grande", "a".repeat(49), "Ⅳ texto", "org.app1", "++", "a\u0301")
        for (q in queries) {
            val scores = apps.mapNotNull { app -> AppMatcher.score(q, app)?.let { it to app } }
            val sorted = scores.sortedWith(compareBy({ it.first }, { it.second.normalized }))
            assertEquals(q, sorted.map { it.second }, AppMatcher.rank(q, apps))
            assertEquals(q, sorted.filter { it.first == 5 }.map { it.second }, AppMatcher.weak(q, apps))
            val filter = AppMatcher.labelFilter(q)
            for (app in apps) {
                val expected = (AppMatcher.score(q, app) ?: 9) <= 4 || app.packageName.contains(q, true)
                assertEquals(q, expected, filter(app))
            }
        }
        val alpha = App("Notas", "org.one")
        val beta = App("Notas", "org.two")
        assertEquals(listOf(beta, alpha), AppMatcher.rank("not", listOf(beta, alpha, beta), true))
        assertNull(AppMatcher.uniqueExact("nótas", listOf(beta, alpha)))
        assertSame(alpha, AppMatcher.uniqueExact("nótas", listOf(alpha, alpha)))
    }

    @Test fun prefixTiesKeepTheFirstAppAndNeverCutPastTheEnd() {
        val a = App("Google Maps", "org.a")
        val b = a.copy(packageName = "org.b")
        val result = AppGhost.predict("google ", listOf(a, b), emptyMap(), { false })
        assertSame(a, result?.app)
        assertEquals("Maps", result?.suffix)
        assertNull(AppGhost.predict("a\u0301", listOf(App("Á", "org.a")), emptyMap(), { false }))
    }
}
