/*
 * Terminal Launcher
 * Copyright (C) 2026 Terminal Launcher contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.cyberdi3go.penguinshell.core

import io.github.cyberdi3go.penguinshell.api.TerminalSettings
import io.github.cyberdi3go.penguinshell.data.ConfigSchema
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class Batch1213Test {

    @Test fun appKeyParsesMainAndWorkProfile() {
        assertEquals(AppKey.Parts("com.a.b", null), AppKey.parse("com.a.b"))
        assertEquals(AppKey.Parts("com.a.b", 10L), AppKey.parse("com.a.b@10"))
        assertEquals("com.a.b@10", AppKey.of("com.a.b", 10L))
        assertNull(AppKey.parse("nodots"))
        assertNull(AppKey.parse("com.a.b@x"))
        assertNull(AppKey.parse("com.a.b@1;rm"))
        assertTrue(AppTags.validPackage("com.a.b@10"))
    }

    @Test fun hiddenSanitizedAndBounded() {
        val l = AppPrefs.sanitizeHidden(listOf(" com.a.b ", "com.a.b", "bad", "com.c.d@3"))
        assertEquals(listOf("com.a.b", "com.c.d@3"), l)
        assertEquals(AppPrefs.MAX_HIDDEN, AppPrefs.sanitizeHidden((0..900).map { "com.x.p$it" }).size)
    }

    @Test fun usageRecordIsBounded() {
        val m = LinkedHashMap<String, AppPrefs.Usage>()
        for (i in 0..AppPrefs.MAX_USAGE + 20) AppPrefs.record(m, "com.x.p$i", i.toLong())
        assertEquals(AppPrefs.MAX_USAGE, m.size)
        assertFalse("com.x.p0" in m)
        AppPrefs.record(m, "bad key", 5)
        assertEquals(AppPrefs.MAX_USAGE, m.size)
        AppPrefs.record(m, "com.x.p50", 9999)
        assertEquals(AppPrefs.Usage(2, 9999), m["com.x.p50"])
    }

    @Test fun sortModes() {
        val apps = listOf(AppMatcher.App("Beta", "com.b.b"), AppMatcher.App("alpha", "com.a.a"), AppMatcher.App("Gamma", "com.g.g"))
        val u = mapOf("com.g.g" to AppPrefs.Usage(1, 300), "com.b.b" to AppPrefs.Usage(5, 100))
        fun s(m: String) = AppPrefs.sort(apps, m, u, { it.packageName }, { it.label }).map { it.label }
        assertEquals(listOf("alpha", "Beta", "Gamma"), s("name"))
        assertEquals(listOf("Gamma", "Beta", "alpha"), s("recent"))
        assertEquals(listOf("Beta", "Gamma", "alpha"), s("frequent"))
    }

    @Test fun rankKeepsUsageOrderOnTies() {
        val apps = listOf(AppMatcher.App("Maps Two", "com.m.two"), AppMatcher.App("Maps One", "com.m.one"))
        assertEquals("Maps One", AppMatcher.rank("maps", apps).first().label)
        assertEquals("Maps Two", AppMatcher.rank("maps", apps, keepOrder = true).first().label)
        val s = Suggester.suggest("maps", emptyList(), emptyList(), apps, 8, appOrder = true)
        assertEquals("open Maps Two", s.first())
    }

    @Test fun hideIsMutatingButListingIsNot() {
        assertTrue(MutatingCommands.isMutating("hide", listOf("maps")))
        assertTrue(MutatingCommands.isMutating("unhide", listOf("maps")))
        assertFalse(MutatingCommands.isMutating("hide", emptyList()))
        assertFalse(MutatingCommands.isMutating("shortcuts", listOf("maps")))
    }

    @Test fun appSortSettingKey() {
        val k = ConfigSchema.find("app-sort")!!
        assertEquals("recent", k.parse(" Recent "))
        assertNull(k.parse("random"))
        assertEquals("frequent", k.get(k.set(TerminalSettings(), "frequent")))
        assertEquals("name", TerminalSettings().appSort)
    }
}
