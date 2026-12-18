// SPDX-License-Identifier: GPL-3.0-or-later
package org.nivoshell.penguinshell.ui.settings

import android.content.pm.ApplicationInfo
import org.junit.Assert.*
import org.junit.Test

class MobileRemovalTest {
    private val self = "lab.launcher"

    @Test fun resolvesOnlyValidCurrentProfilePackages() {
        assertEquals("local.mail", removalPackage("local.mail", self))
        assertEquals("local.mail", removalPackage("local.mail/local.mail.Inbox", self))
        for (key in listOf(
            self, "$self/lab.launcher.Main", "local.mail@5", "local.mail/local.mail.Inbox@0",
            "local.mail@0", "local.mail@99999999999", "package:local.mail", "Mail", "local.mail\n",
            "local.mail?q=1", "local.mail/", "local.mail/other@5", "local." + "a".repeat(250)
        )) assertNull(key, removalPackage(key, self))
    }

    @Test fun distinguishesRemovingAnAppFromRemovingOnlyASystemUpdate() {
        val installed = ApplicationInfo.FLAG_INSTALLED
        assertTrue(isInstalledUserApp(installed))
        assertTrue(isInstalledUserApp(installed or ApplicationInfo.FLAG_STOPPED))
        assertFalse(isInstalledUserApp(0))
        assertFalse(isInstalledUserApp(ApplicationInfo.FLAG_STOPPED))
        assertFalse(isInstalledUserApp(installed or ApplicationInfo.FLAG_SYSTEM))
        assertFalse(isInstalledUserApp(installed or ApplicationInfo.FLAG_UPDATED_SYSTEM_APP))
        assertFalse(isInstalledUserApp(installed or ApplicationInfo.FLAG_SYSTEM or ApplicationInfo.FLAG_UPDATED_SYSTEM_APP))
    }
}
