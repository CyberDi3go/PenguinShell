// SPDX-License-Identifier: GPL-3.0-or-later
package org.nivoshell.penguinshell.core

import org.junit.Assert.assertEquals
import org.junit.Test

class HandyAppsTest {
    private val day = 24 * 3_600_000L
    private val now = 400 * day

    @Test fun recentHabitsWinOverOldOnes() {
        val usage = mapOf(
            "org.example.old" to AppPrefs.Usage(60, now - 60 * day),
            "org.example.daily" to AppPrefs.Usage(12, now - day),
            "org.example.weekly" to AppPrefs.Usage(8, now - 6 * day),
            "org.example.once" to AppPrefs.Usage(1, now),
        )
        assertEquals(listOf("org.example.daily", "org.example.weekly", "org.example.old"),
            AppPrefs.handy(usage, now, 5) { true })
        assertEquals("Apps that are hidden or already on Home stay out", listOf("org.example.weekly"),
            AppPrefs.handy(usage, now, 1) { it != "org.example.daily" })
    }

    @Test fun aClockThatWentBackDoesNotInflateTheCount() {
        val usage = mapOf("a" to AppPrefs.Usage(3, now + 90 * day), "b" to AppPrefs.Usage(4, now))
        assertEquals(listOf("b", "a"), AppPrefs.handy(usage, now, 5) { true })
    }
}
