package io.github.cyberdi3go.penguinshell.ui

import io.github.cyberdi3go.penguinshell.ui.components.BackgroundGestures
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BackgroundGesturesTest {
    private fun fire(action: String): String {
        var out = ""
        BackgroundGestures.run(action, onClear = { out = "clear" }, onPalette = { out = "palette" })
        return out
    }

    @Test fun runsConfiguredAction() {
        assertEquals("clear", fire("clear"))
        assertEquals("palette", fire("palette"))
        assertEquals("", fire("none"))
        assertEquals("", fire("weird"))
    }

    @Test fun noneDisablesLongPress() {
        assertTrue(BackgroundGestures.longPressEnabled("palette"))
        assertTrue(BackgroundGestures.longPressEnabled("clear"))
        assertFalse(BackgroundGestures.longPressEnabled("none"))
    }

    @Test fun cyclesValues() {
        assertEquals("copy", BackgroundGestures.next("clear"))
        assertEquals("none", BackgroundGestures.next("copy"))
        assertEquals("clear", BackgroundGestures.next("none"))
        assertEquals("clear", BackgroundGestures.next("bogus"))
    }
}
