// SPDX-License-Identifier: GPL-3.0-or-later
package org.nivoshell.penguinshell.ui.terminal

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PromptPlacementTest {
    @Test fun highZoomStillUsesTheRightSideWithOrWithoutTheFrame() {
        // 17 caracteres a 32 px por celda. Quedan tres celdas dentro del marco.
        for (width in listOf(640, 704, 1450)) {
            assertTrue(PromptPlacement.fits(width, prompt = 544, inputRoom = 64))
        }
    }

    @Test fun exactFitIncludesTheCursor() {
        assertTrue(PromptPlacement.fits(608, prompt = 544, inputRoom = 64))
        assertFalse(PromptPlacement.fits(607, prompt = 544, inputRoom = 64))
    }

    @Test fun usesBothGlyphsMeasuredTogetherAtFractionalZoom() {
        // 13,4 px por celda. Medir por separado exigiría 28 px en vez de 27.
        assertTrue(PromptPlacement.fits(401, prompt = 374, inputRoom = 27))
        assertFalse(PromptPlacement.fits(400, prompt = 374, inputRoom = 27))
    }

    @Test fun emptyPromptUsesTheEntireFieldAndLongPromptWraps() {
        assertTrue(PromptPlacement.fits(18, prompt = 0, inputRoom = 30))
        assertFalse(PromptPlacement.fits(340, prompt = 340, inputRoom = 30))
        assertFalse(PromptPlacement.fits(340, prompt = 880, inputRoom = 30))
        assertTrue(PromptPlacement.fits(960, prompt = 880, inputRoom = 30))
    }

    @Test fun longDirectoryReservesOneInputLineInLimitedHeight() {
        assertEquals(148, PromptPlacement.heightLimit(180, 32))
        assertEquals(0, PromptPlacement.heightLimit(17, 32))
        assertEquals(Int.MAX_VALUE, PromptPlacement.heightLimit(Int.MAX_VALUE, 32))
    }
}
