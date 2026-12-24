// SPDX-License-Identifier: GPL-3.0-or-later
package org.nivoshell.penguinshell.ui.settings

import java.time.LocalDateTime
import org.junit.Assert.*
import org.junit.Test
import org.nivoshell.penguinshell.api.TerminalSettings

class ProfileShiftTest {
    // 21 December 2026 is a Monday.
    private fun at(day: Int, hour: Int, minute: Int = 0) = LocalDateTime.of(2026, 12, day, hour, minute)
    private val work = ProfileShift("Trabajo", 31, 8, 15)
    private val night = ProfileShift("Guardia", 1 shl 6, 22, 8)

    @Test fun aTurnCoversItsHoursAndNothingElse() {
        for ((now, name) in listOf(at(21, 8) to "Trabajo", at(25, 14, 59) to "Trabajo", at(21, 7, 59) to null,
            at(21, 15) to null, at(26, 10) to null))
            assertEquals(now.toString(), name, ProfileShift.current(listOf(work), now)?.shift?.profile)
    }

    @Test fun anOvernightTurnBelongsToTheDayItStarts() {
        val before = ProfileShift.current(listOf(night), at(20, 23))
        val after = ProfileShift.current(listOf(night), at(21, 7, 59))
        assertEquals("Guardia", before?.shift?.profile)
        // The same turn on both sides of midnight, so it changes the profile only once.
        assertEquals(before?.id, after?.id)
        assertNull(ProfileShift.current(listOf(night), at(21, 8)))
        assertNull(ProfileShift.current(listOf(night), at(21, 23)))
        assertNotEquals(before?.id, ProfileShift.current(listOf(night), at(27, 23))?.id)
    }

    @Test fun equalHoursMeanAWholeDayAndTheFirstTurnWins() {
        val all = ProfileShift("Casa", 127, 0, 0)
        assertEquals("Casa", ProfileShift.current(listOf(work, all), at(21, 20))?.shift?.profile)
        assertEquals("Trabajo", ProfileShift.current(listOf(work, all), at(21, 9))?.shift?.profile)
        assertEquals("Casa", ProfileShift.current(listOf(all, work), at(21, 9))?.shift?.profile)
    }

    @Test fun savedTurnsSurviveAndDamagedOnesAreDropped() {
        val all = listOf(work, night)
        assertEquals(all, ProfileShift.parse(ProfileShift.render(all)))
        assertEquals(emptyList<ProfileShift>(), ProfileShift.parse(null))
        assertEquals(listOf(work), ProfileShift.parse("a|0|1|2;;x|1|24|3;y|1|2;\$(id)|1|2|3;Trabajo|31|8|15;z|200|1|2"))
        assertEquals(ProfileShift.MAX, ProfileShift.parse(List(20) { "p$it|1|1|2" }.joinToString(";")).size)
    }

    @Test fun readyLooksOnlyUseThingsThatExistAndDifferFromEachOther() {
        val base = TerminalSettings()
        for (look in ReadyLook.entries) {
            val s = look.applyTo(base)
            assertTrue(look.name, s.themeId in org.nivoshell.penguinshell.ui.theme.TerminalThemes.ids)
            assertEquals(look.name, look.scene, MobilePhoto.source(look.scene, false))
            // Your apps, gestures and names are not part of a look.
            assertEquals(base, s.copy(themeId = base.themeId, mobileTintIcons = base.mobileTintIcons, mobileMinimalIcons = base.mobileMinimalIcons))
        }
        assertEquals(ReadyLook.entries.size, ReadyLook.entries.map { it.theme }.distinct().size)
    }

    @Test fun savingBatteryKeepsBothOlderKeys() {
        val base = TerminalSettings()
        for (mode in SaverMotion.entries)
            assertEquals(mode, SaverMotion.of(base.copy(mobilePauseOnSaver = mode.pause, mobileReduceFps = mode.reduce)))
        assertEquals(SaverMotion.Still, SaverMotion.of(base.copy(mobilePauseOnSaver = true, mobileReduceFps = false)))
    }

    @Test fun resettingTheTouchHomeKeepsEverythingElse() {
        val s = TerminalSettings(favorites = listOf("a"), themeId = "ice", hideNavBar = true, mobileIconSize = 40,
            mobileSwipeUp = "terminal", mobileLayout = "orbit", mobileTintIcons = true)
        val fresh = TerminalSettings()
        val reset = s.withDefaultMobile()
        assertEquals(fresh.copy(favorites = listOf("a"), themeId = "ice", hideNavBar = true), reset)
    }

    @Test fun textStaysReadableOverAWhitePhoto() {
        for (tone in GlassTone.entries) {
            // Blending in sRGB, like the screen does.
            fun mix(a: Float, b: Float, t: Float) = a + (b - a) * t
            fun blend(below: androidx.compose.ui.graphics.Color, top: androidx.compose.ui.graphics.Color, t: Float) =
                androidx.compose.ui.graphics.Color(mix(below.red, top.red, t), mix(below.green, top.green, t), mix(below.blue, top.blue, t))
            val veil = blend(androidx.compose.ui.graphics.Color.White, GlassInk.night, tone.veil)
            val card = blend(veil, androidx.compose.ui.graphics.Color(0xff2b3b52), tone.card)
            val ratio = org.nivoshell.penguinshell.ui.theme.ThemeContrast::ratio
            assertTrue(tone.name, ratio(GlassInk.text, veil) >= 4.5)
            assertTrue(tone.name, ratio(GlassInk.text, card) >= 4.5)
            assertTrue(tone.name + ratio(GlassInk.soft, card), ratio(GlassInk.soft, card) >= 4.5)
        }
    }
}
