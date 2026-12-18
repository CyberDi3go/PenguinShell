// SPDX-License-Identifier: GPL-3.0-or-later
package org.nivoshell.penguinshell.ui.settings

import org.junit.Assert.*
import org.junit.Test
import org.nivoshell.penguinshell.api.HomeEntry
import org.nivoshell.penguinshell.api.HomeListing

class ExchangePickerTest {
    private val dir = HomeEntry("Documentos", true, 0, 0, Any())
    private val file = HomeEntry("Resumen anual.pdf", false, 42, 0, Any())
    private val listing = HomeListing(listOf(dir), listOf(dir, file), false, Any())
    private val picker = ExchangePicker()

    @Test fun exportOnlyPicksTheVisibleFileOnce() {
        assertFalse(picker.start(null, file))
        assertFalse(picker.start(listing, dir))
        assertFalse(picker.start(listing, file.copy(identity = Any())))
        assertTrue(picker.start(listing, file))
        assertFalse(picker.start(listing, null))
        assertNull(picker.finish(listing, export = false, cancelled = false))
        val export = checkNotNull(picker.finish(listing, export = true, cancelled = false))
        assertSame(file, export.source)
        assertSame(listing, export.folder)
        assertFalse(picker.active)
        assertNull(picker.finish(listing, export = true, cancelled = false))
    }

    @Test fun cancellingSaveNeverCopiesAndAllowsRetryOrImport() {
        repeat(2) {
            assertTrue(picker.start(listing, file))
            assertNull(picker.finish(listing, export = true, cancelled = true))
            assertFalse(picker.active)
        }
        assertTrue(picker.start(listing, null))
        val import = checkNotNull(picker.finish(listing, export = false, cancelled = false))
        assertNull(import.source)
        assertSame(listing, import.folder)
    }

    @Test fun staleResultsCannotBeRedirectedAfterNavigatingOrReopening() {
        for (source in listOf(file, null)) {
            assertTrue(picker.start(listing, source))
            assertNull(picker.finish(listing.copy(), export = source != null, cancelled = false))
            assertFalse(picker.active)
            assertNull(ExchangePicker().finish(listing, export = source != null, cancelled = false))
        }
    }
}
