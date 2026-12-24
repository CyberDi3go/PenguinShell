// SPDX-License-Identifier: GPL-3.0-or-later
package org.nivoshell.penguinshell.data

import org.junit.Assert.*
import org.junit.Test
import org.nivoshell.penguinshell.api.TerminalSettings
import org.nivoshell.penguinshell.commands.SetCommand
import org.nivoshell.penguinshell.ui.settings.MotionStyle
import org.nivoshell.penguinshell.ui.settings.withDefaultBalls
import org.nivoshell.penguinshell.core.HomeAction
import org.nivoshell.penguinshell.core.HomeGesture

class MobileSettingsTest {
    private fun load(text: String, base: TerminalSettings = TerminalSettings()): TerminalSettings {
        val ok = ConfigParser.parse(text) as ConfigParser.Result.Ok
        return SettingsStoreImpl.sanitize(ok.parsed.applyTo(base))
    }

    @Test fun upgradingKeepsFavoritesAndLeavesMotionOnInBatterySaver() {
        val settings = load("fav = app.notes\napp-sort = frequent\nanim = on")
        assertEquals(listOf("app.notes"), settings.favorites)
        assertEquals("frequent", settings.appSort)
        assertTrue(settings.anim)
        assertEquals(80, settings.mobileIconSize)
        assertFalse(settings.mobileSearchButton)
        assertFalse(settings.mobileDrawerButton)
        assertFalse(settings.mobileReduceFps)
        assertEquals(100, settings.mobileIntensity)
        assertEquals(100, settings.mobileShakeSensitivity)
        assertFalse(settings.mobileMinimalIcons)
        assertTrue(settings.mobileStatusBar)
        assertTrue(settings.mobileCollisionHaptics)
        // Relief, rebound and connections from the start. The trail is a choice.
        assertTrue(settings.mobileShadow && settings.mobileLinks && settings.mobileFieldGestures)
        assertEquals("line", settings.mobileLinkStyle)
        assertEquals(50, settings.mobileElasticity)
        assertTrue(settings.mobilePhysics)
        assertEquals("", settings.mobileOrder)
        assertFalse(settings.mobileMotionLight || settings.mobileLively)
        assertEquals("magnet", settings.mobileHold)
        assertFalse(settings.mobileGravity)
        assertFalse(settings.mobileAutoRotate)
        assertFalse(settings.mobilePauseOnSaver)
    }

    @Test fun mobileChoicesSurviveRestartAndPartialConfigurationImports() {
        val altered = TerminalSettings(
            mobileDrawerButton = true, mobileSearchButton = true, mobileReduceFps = true,
            mobileShakeSensitivity = 68,
            mobileIconSize = 53, mobileIntensity = 128, mobileGravity = true, mobileAutoRotate = true,
            mobilePauseOnSaver = true, mobileMinimalIcons = true, mobileStatusBar = false,
            mobileCollisionHaptics = true, mobilePhysics = false, mobileOrder = "app.photos,terminal,@group/red", mobileMotionLight = true, mobileLively = true,
            mobileLayout = "orbit", mobileElasticity = 55, mobileSmooth = false,
            mobileFieldGestures = true, mobileLinks = true,
            mobileDrawerStyle = "names", mobileLetterRail = false, mobileFrequent = false, mobileShadow = true,
            mobileGroups = "red,mi-trabajo",
            favorites = listOf("app.music", "app.photos")
        )
        assertEquals(altered, load(ConfigParser.render(altered)))
        assertEquals(altered.copy(mobileGravity = false), load("icon-gravity = off", altered))
        val reset = SetCommand.change(altered, "icon-size", "default") as SetCommand.Outcome.Changed
        assertEquals(altered.copy(mobileIconSize = 80), reset.next)
    }

    @Test fun gesturesRemainAvailableAndControlsAreIndependent() {
        val old = load("icon-size = 44")
        assertEquals(44, old.mobileIconSize)
        assertEquals(old.copy(mobileSearchButton = true), load("search-button = on", old))
        assertEquals(old.copy(mobileDrawerButton = true), load("drawer-button = on", old))
        assertEquals(old.copy(mobileReduceFps = true), load("saver-fps = on", old))
    }

    @Test fun mobileStatusBarIsIndependentOfTheTerminalHeaderAndNavigation() {
        val base = TerminalSettings(showHeader = true, hideNavBar = false, mobileAutoRotate = true)
        val hidden = load("mobile-status = off", base)
        assertEquals(base.copy(mobileStatusBar = false), hidden)
        assertEquals(hidden, load("mobile-rotate = on", hidden))
        val reset = SetCommand.change(hidden, "mobile-status", "default") as SetCommand.Outcome.Changed
        assertEquals(base, reset.next)
    }

    @Test fun collisionHapticsDoNotEnableTerminalFeedback() {
        val base = TerminalSettings(haptic = false, mobileGravity = true, mobileCollisionHaptics = false)
        val enabled = load("icon-haptics = on", base)
        assertEquals(base.copy(mobileCollisionHaptics = true), enabled)
        assertEquals(enabled.copy(haptic = true), load("haptic = on", enabled))
        val reset = SetCommand.change(base, "icon-haptics", "default") as SetCommand.Outcome.Changed
        assertEquals(enabled, reset.next)
    }

    @Test fun lightIsIndependentOfHapticsOrMotion() {
        val base = TerminalSettings(mobileCollisionHaptics = true, mobileGravity = true)
        val lit = load("icon-light = on", base)
        assertEquals(base.copy(mobileMotionLight = true), lit)
        val reset = SetCommand.change(lit, "icon-light", "default") as SetCommand.Outcome.Changed
        assertEquals(base, reset.next)
    }

    @Test fun theFirstBuildTurnsQuietButKeepsWhatTheUserChose() {
        val first = TerminalSettings(mobileElasticity = 80, mobileLinks = true, mobileFieldGestures = true,
            mobileMotionLight = true, mobileMinimalIcons = true, favorites = listOf("app.music"))
        val calm = SettingsStoreImpl.quiet(first)
        assertEquals(35, calm.mobileElasticity)
        assertFalse(calm.mobileLinks || calm.mobileFieldGestures || calm.mobileMotionLight || calm.mobileMinimalIcons)
        // Both steps run in a row for a phone that skipped build 52. It ends like a new one.
        assertEquals(TerminalSettings(favorites = listOf("app.music")), SettingsStoreImpl.relief(calm))
        val chosen = first.copy(mobileElasticity = 60, mobileHold = "terminal", mobileIconSize = 52, mobileGravity = true)
        val quiet = SettingsStoreImpl.quiet(chosen)
        assertEquals(listOf(60, "terminal", 52, true),
            listOf(quiet.mobileElasticity, quiet.mobileHold, quiet.mobileIconSize, quiet.mobileGravity))
    }

    @Test fun buildFiftyTwoGetsItsReliefBackButKeepsWhatTheUserChose() {
        val plain = TerminalSettings(mobileElasticity = 35, mobileShadow = false, mobileLinks = false,
            mobileFieldGestures = false, mobileCollisionHaptics = false, favorites = listOf("app.music"))
        assertEquals(TerminalSettings(favorites = listOf("app.music")), SettingsStoreImpl.relief(plain))
        val chosen = plain.copy(mobileElasticity = 0, mobilePhysics = false, mobileMinimalIcons = true,
            mobileLively = true, mobileIconSize = 52, mobileHold = "terminal", mobileLinkStyle = "stars", haptic = false)
        val back = SettingsStoreImpl.relief(chosen)
        assertEquals(chosen.copy(mobileShadow = true, mobileLinks = true, mobileFieldGestures = true,
            mobileCollisionHaptics = true), back)
    }

    @Test fun everyConnectionStyleSurvivesARestart() {
        for (style in org.nivoshell.penguinshell.data.ConfigSchema.MOBILE_LINK_STYLES) {
            val next = TerminalSettings(mobileLinkStyle = style)
            assertEquals(style, load(ConfigParser.render(next)).mobileLinkStyle)
        }
        assertTrue(ConfigParser.parse("link-style = rope") is ConfigParser.Result.Fail)
        assertEquals("line", SettingsStoreImpl.sanitize(TerminalSettings(mobileLinkStyle = "?")).mobileLinkStyle)
    }

    @Test fun ballStylesAreIndependentAndOldBackupsKeepGravity() {
        val old = load("icon-gravity = on")
        assertEquals(MotionStyle.Gravity, MotionStyle.of(old))
        for (style in MotionStyle.entries) {
            val next = style.applyTo(old)
            assertEquals(style, MotionStyle.of(load(ConfigParser.render(next))))
        }
        assertEquals(TerminalSettings(), load("icon-gravity = off", old))
        for (bad in listOf("icon-layout = spiral", "icon-elasticity = 101", "icon-elasticity = -1", "icon-smooth = 60",
            "icon-field = maybe", "icon-links = 2")) {
            assertTrue(bad, ConfigParser.parse(bad) is ConfigParser.Result.Fail)
        }
        val raw = SettingsStoreImpl.sanitize(TerminalSettings(mobileLayout = "?", mobileElasticity = 900))
        assertEquals("free", raw.mobileLayout)
        assertEquals(100, raw.mobileElasticity)
        val base = TerminalSettings(mobileIconSize = 60)
        assertEquals(base, base.copy(mobileLayout = "order", mobileElasticity = 0, mobileLinks = true).withDefaultBalls())
    }

    @Test fun shakeSensitivityCanBeMutedAndRestoredIndependently() {
        val base = TerminalSettings(mobileGravity = true, mobileIntensity = 128)
        for (v in listOf(0, 1, 50, 75, 100, 150)) {
            val changed = load("shake-sensitivity = $v", base)
            assertEquals(base.copy(mobileShakeSensitivity = v), changed)
            assertEquals(changed, load(ConfigParser.render(changed)))
        }
        for (v in listOf("-1", "151", "80.2", "NaN", "2147483648")) {
            assertTrue(ConfigParser.parse("shake-sensitivity = $v") is ConfigParser.Result.Fail)
        }
        val muted = SettingsStoreImpl.sanitize(base.copy(mobileShakeSensitivity = -1))
        assertEquals(base.copy(mobileShakeSensitivity = 0), muted)
        assertEquals(150, SettingsStoreImpl.sanitize(base.copy(mobileShakeSensitivity = 200)).mobileShakeSensitivity)
        val reset = SetCommand.change(muted, "shake-sensitivity", "default") as SetCommand.Outcome.Changed
        assertEquals(base, reset.next)
    }

    @Test fun invalidSettingsAreRejectedAndRawImportsAreBounded() {
        for (speed in listOf(60, 91, 100, 140)) assertEquals(speed, load("icon-intensity = $speed").mobileIntensity)
        for (speed in listOf("59", "141", "infinity", "89.9", "2147483648")) {
            assertTrue(ConfigParser.parse("icon-intensity = $speed") is ConfigParser.Result.Fail)
        }
        assertEquals(140, SettingsStoreImpl.sanitize(TerminalSettings(mobileIntensity = 900)).mobileIntensity)
        assertEquals(60, SettingsStoreImpl.sanitize(TerminalSettings(mobileIntensity = -42)).mobileIntensity)
        for (size in listOf(28, 29, 44, 80)) assertEquals(size, load("icon-size = $size").mobileIconSize)
        for (bad in listOf("icon-size = 27", "icon-size = 81", "icon-size = 40.5", "icon-size = NaN",
            "icon-gravity = sometimes", "mobile-rotate = 4", "pause-saver = -1", "simple-icons = ?",
            "icon-light = auto", "mobile-status = 2", "mobile-status = on\nmobile-status = off", "icon-haptics = 3",
            "icon-size = 44\nicon-size = 55")) {
            assertTrue(bad, ConfigParser.parse(bad) is ConfigParser.Result.Fail)
        }
        assertEquals(28, SettingsStoreImpl.sanitize(TerminalSettings(mobileIconSize = Int.MIN_VALUE)).mobileIconSize)
        assertEquals(80, SettingsStoreImpl.sanitize(TerminalSettings(mobileIconSize = Int.MAX_VALUE)).mobileIconSize)
    }

    @Test fun gesturesAcceptOnlyTheClosedListOfActions() {
        val upgraded = load("icon-size = 60")
        assertEquals("drawer", upgraded.mobileSwipeUp)
        assertEquals("notifications", upgraded.mobileSwipeDown)
        assertEquals("search", upgraded.mobileSwipeLeft)
        assertEquals("search", upgraded.mobileSwipeRight)
        assertEquals("reach", upgraded.mobileDoubleTap)
        assertEquals("magnet", upgraded.mobileHold)
        assertTrue(ConfigParser.parse("swipe-up = magnet") is ConfigParser.Result.Fail)
        for (gesture in HomeGesture.entries) for (action in gesture.actions) {
            val next = SetCommand.change(upgraded, gesture.key, action.token) as? SetCommand.Outcome.Changed
            val changed = next?.next ?: upgraded
            assertEquals(action, gesture.action(changed))
            assertEquals(changed, load(ConfigParser.render(changed)))
        }
        for (bad in listOf("open org.example", "rm -rf", "", "linux"))
            assertTrue(bad, ConfigParser.parse("double-tap = $bad") is ConfigParser.Result.Fail)
        // A value written by another version falls back to that gesture's own default.
        val foreign = SettingsStoreImpl.sanitize(TerminalSettings(mobileSwipeUp = "launch", mobileHold = "x"))
        assertEquals(TerminalSettings(), foreign)
    }

    @Test fun theDrawerWarningDependsOnEveryRouteToIt() {
        val base = TerminalSettings()
        assertTrue(HomeGesture.reachesDrawer(base))
        val closed = base.copy(mobileSwipeUp = "terminal")
        assertFalse(HomeGesture.reachesDrawer(closed))
        assertTrue(HomeGesture.reachesDrawer(closed.copy(mobileDrawerButton = true)))
        assertTrue(HomeGesture.reachesDrawer(closed.copy(mobileDoubleTap = "drawer")))
    }

    @Test fun iconPackIsAPackageNameAndNothingElse() {
        assertEquals("", load("icon-pack = none").mobileIconPack)
        val chosen = load("icon-pack = org.example.icons\ntint-icons = on")
        assertEquals("org.example.icons", chosen.mobileIconPack)
        assertTrue(chosen.mobileTintIcons)
        assertEquals(chosen, load(ConfigParser.render(chosen)))
        for (bad in listOf("icons", "../data", "org.example/icons", "org.example;ls", "org..icons"))
            assertTrue(bad, ConfigParser.parse("icon-pack = $bad") is ConfigParser.Result.Fail)
    }
}
