// SPDX-License-Identifier: GPL-3.0-or-later
package org.nivoshell.penguinshell.ui.snap

import android.app.Application
import android.content.Context
import android.content.SharedPreferences
import androidx.activity.compose.LocalActivityResultRegistryOwner
import androidx.activity.result.ActivityResultRegistry
import androidx.activity.result.ActivityResultRegistryOwner
import androidx.activity.result.contract.ActivityResultContract
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.core.app.ActivityOptionsCompat
import app.cash.paparazzi.DeviceConfig
import app.cash.paparazzi.Paparazzi
import org.junit.Rule
import org.junit.Test
import org.nivoshell.penguinshell.api.TerminalSettings
import org.nivoshell.penguinshell.ui.LocalAnimationsEnabled
import org.nivoshell.penguinshell.ui.Screen
import org.nivoshell.penguinshell.ui.TerminalViewModel
import org.nivoshell.penguinshell.ui.settings.*

/** The whole settings screen, over a scene of the touch home. All names are invented. */
class StudioSnapshots {
    @get:Rule val paparazzi = Paparazzi(deviceConfig = DeviceConfig.PIXEL_5,
        theme = "android:Theme.Material.NoActionBar", showSystemUi = false)

    private val owner = object : ActivityResultRegistryOwner {
        override val activityResultRegistry = object : ActivityResultRegistry() {
            override fun <I, O> onLaunch(requestCode: Int, contract: ActivityResultContract<I, O>, input: I,
                options: ActivityOptionsCompat?) = Unit
        }
    }

    private fun shot(section: StudioSection? = null, look: ReadyLook = ReadyLook.Penguin, font: Float = 1f,
                     change: (TerminalSettings) -> TerminalSettings = { it }, prepare: (Studio) -> Unit = {}) {
        val app = SnapshotApp(paparazzi.context)
        val vm = TerminalViewModel(app)
        val studio = Studio(app)
        look.applyTo(studio)
        prepare(studio)
        val s = change(look.applyTo(TerminalSettings(host = "penguin", favorites = List(5) { "org.example.a$it" })))
        paparazzi.snapshot {
            CompositionLocalProvider(LocalAnimationsEnabled provides false, LocalActivityResultRegistryOwner provides owner,
                LocalDensity provides Density(LocalDensity.current.density, font)) {
                Box(Modifier.fillMaxSize()) {
                    val theme = studio.resolve(s.themeId)
                    MobileBackdrop(studio, theme, null)
                    StudioScreen(vm, s, studio, theme, null, Screen.Settings, PaddingValues(top = 26.dp), section) {}
                }
            }
        }
    }

    private fun profiles(studio: Studio) {
        val s = TerminalSettings()
        kotlinx.coroutines.runBlocking {
            studio.profiles.replace(listOf("Trabajo", "Guardia de noche", "Casa").map { LauncherProfile.of(it, s, studio.style()) })
        }
        studio.profiles.use("Trabajo")
        studio.profiles.replaceShifts(listOf(ProfileShift("Trabajo", 31, 8, 15), ProfileShift("Guardia de noche", 96, 22, 8)))
    }

    @Test fun landing() = shot()
    @Test fun landingOverDunes() = shot(look = ReadyLook.Dusk)
    @Test fun landingWithLargeText() = shot(font = 1.7f)
    @Test fun icons() = shot(StudioSection.Icons, ReadyLook.Aurora)
    @Test fun motion() = shot(StudioSection.Motion)
    @Test fun motionWithoutPhysics() = shot(StudioSection.Motion, change = { it.copy(mobilePhysics = false) })
    @Test fun gestures() = shot(StudioSection.Gestures, ReadyLook.Polar)
    @Test fun wallpaper() = shot(StudioSection.Wallpaper, ReadyLook.Forest)
    @Test fun drawer() = shot(StudioSection.Drawer, ReadyLook.Aurora)
    @Test fun widgets() = shot(StudioSection.Widgets)
    @Test fun linuxFiles() = shot(StudioSection.Exchange)
    @Test fun styles() = shot(StudioSection.Styles, ReadyLook.Polar)
    @Test fun colors() = shot(StudioSection.Menus, ReadyLook.Dusk)
    @Test fun display() = shot(StudioSection.Display, ReadyLook.Paper)
    @Test fun themes() = shot(StudioSection.Themes, ReadyLook.Servers)
    @Test fun terminalBackground() = shot(StudioSection.Background, ReadyLook.Phosphor)
    @Test fun reading() = shot(StudioSection.Reading)
    @Test fun input() = shot(StudioSection.Input)
    @Test fun prompt() = shot(StudioSection.Identity)
    @Test fun promptColor() = shot(StudioSection.PromptColor)
    @Test fun session() = shot(StudioSection.Session)
    @Test fun backup() = shot(StudioSection.Backup)
    @Test fun savedProfiles() = shot(StudioSection.Profiles, prepare = ::profiles)
    @Test fun schedule() = shot(StudioSection.Schedule, ReadyLook.Aurora, prepare = ::profiles)
    @Test fun reset() = shot(StudioSection.Reset)
    @Test fun frostedBar() = shot(StudioSection.Custom, ReadyLook.Dusk)
    @Test fun tabsWithLargeText() = shot(StudioSection.Reading, font = 1.7f)
}

/** Preferences in memory. The rendering library has no real storage behind a context. */
private class MemoryPrefs : SharedPreferences {
    private val values = HashMap<String, Any?>()
    @Suppress("UNCHECKED_CAST") private fun <T> read(key: String?, fallback: T): T = (values[key] ?: fallback) as T
    override fun getAll() = values
    override fun getString(key: String?, fallback: String?) = read(key, fallback)
    override fun getStringSet(key: String?, fallback: MutableSet<String>?) = read(key, fallback)
    override fun getInt(key: String?, fallback: Int) = read(key, fallback)
    override fun getLong(key: String?, fallback: Long) = read(key, fallback)
    override fun getFloat(key: String?, fallback: Float) = read(key, fallback)
    override fun getBoolean(key: String?, fallback: Boolean) = read(key, fallback)
    override fun contains(key: String?) = key in values
    override fun registerOnSharedPreferenceChangeListener(l: SharedPreferences.OnSharedPreferenceChangeListener?) = Unit
    override fun unregisterOnSharedPreferenceChangeListener(l: SharedPreferences.OnSharedPreferenceChangeListener?) = Unit
    override fun edit() = object : SharedPreferences.Editor {
        override fun putString(key: String, value: String?) = apply { values[key] = value }
        override fun putStringSet(key: String, value: MutableSet<String>?) = apply { values[key] = value }
        override fun putInt(key: String, value: Int) = apply { values[key] = value }
        override fun putLong(key: String, value: Long) = apply { values[key] = value }
        override fun putFloat(key: String, value: Float) = apply { values[key] = value }
        override fun putBoolean(key: String, value: Boolean) = apply { values[key] = value }
        override fun remove(key: String) = apply { values.remove(key) }
        override fun clear() = apply { values.clear() }
        override fun commit() = true
        override fun apply() = Unit
    }
}

private class SnapshotApp(base: Context) : Application() {
    private val prefs = HashMap<String, MemoryPrefs>()
    private val dir = java.nio.file.Files.createTempDirectory("studio").toFile().apply { deleteOnExit() }
    init { attachBaseContext(base) }
    override fun getApplicationContext(): Context = this
    override fun getSharedPreferences(name: String?, mode: Int): SharedPreferences = prefs.getOrPut(name.orEmpty()) { MemoryPrefs() }
    override fun getFilesDir() = dir
    override fun getNoBackupFilesDir() = dir
    override fun getCacheDir() = dir
}
