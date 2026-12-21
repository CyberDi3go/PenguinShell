// SPDX-License-Identifier: GPL-3.0-or-later
package org.nivoshell.penguinshell.ui.settings

import org.junit.Assert.*
import org.junit.Test

class NotificationShadeTest {
    class StatusBar(private val allowed: Boolean) {
        var expansions = 0
        fun expandNotificationsPanel() {
            if (!allowed) throw SecurityException()
            expansions++
        }
    }

    @Test fun requestsExpansionOnce() {
        val bar = StatusBar(true)
        assertTrue(requestNotificationShade { bar })
        assertEquals(1, bar.expansions)
    }

    @Test fun unsupportedOrRestrictedDevicesCanFallBackToTheSystemGesture() {
        assertFalse(requestNotificationShade { null })
        assertFalse(requestNotificationShade { Any() })
        assertFalse(requestNotificationShade { throw SecurityException() })
        assertFalse(requestNotificationShade { StatusBar(false) })
    }
}
