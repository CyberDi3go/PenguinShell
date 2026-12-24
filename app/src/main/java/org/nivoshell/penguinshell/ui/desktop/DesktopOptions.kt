// SPDX-License-Identifier: GPL-3.0-or-later
package org.nivoshell.penguinshell.ui.desktop

import android.content.SharedPreferences
import android.content.pm.ActivityInfo
import androidx.compose.runtime.Stable
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.core.content.edit
import kotlin.reflect.KProperty

/** Choices of PC mode. They live only in the private storage of the app. */
@Stable
internal class DesktopOptions(private val prefs: SharedPreferences) {
    private inner class Choice(private val key: String, initial: Int, range: IntRange) {
        private val state = mutableIntStateOf(prefs.getInt(key, initial).coerceIn(range))
        operator fun getValue(owner: Any?, property: KProperty<*>) = state.intValue
        operator fun setValue(owner: Any?, property: KProperty<*>, value: Int) {
            state.intValue = value
            prefs.edit { putInt(key, value) }
        }
    }
    private inner class Switch(private val key: String, initial: Boolean) {
        private val state = mutableStateOf(prefs.getBoolean(key, initial))
        operator fun getValue(owner: Any?, property: KProperty<*>) = state.value
        operator fun setValue(owner: Any?, property: KProperty<*>, value: Boolean) {
            state.value = value
            prefs.edit { putBoolean(key, value) }
        }
    }

    var scale by Choice("scale", 0, -1..1)
    var trackpad by Switch("trackpad", PocketLayout.DEFAULT_TRACKPAD)
    var dock by Choice("dock", 0, 0..2)
    var speed by Choice("speed", 1, 0..DesktopWire.FrameGate.SCREEN)
    var left by Switch("left", false)
    var clipboard by Switch("clipboard", false)
    var awake by Switch("awake", false)
    var sound by Switch("sound", true)
    var pointerSpeed by Choice("pointer-speed", 1, 0..3)
    var pointerSize by Choice("pointer-size", 0, 0..2)
    var invertScroll by Switch("scroll-invert", false)
    var clickFeedback by Switch("click-feedback", false)
    /** See DesktopPads. */
    var gamepad by Choice("gamepad", DesktopPads.AUTO, DesktopPads.AUTO..DesktopPads.DESKTOP)
    /** See DesktopGpu. */
    var gpu by Switch("gpu", true)
    var links by Switch("links", true)
    var orientation by Choice("orientation", 0, 0..2)
    var tab by Choice("tab", 0, 0..3)

    val pointerFactor get() = SPEEDS[pointerSpeed]
    val pointerScale get() = SIZES[pointerSize]
    /** Null leaves the phone as it is. */
    val orientationRequest: Int? get() = when (orientation) {
        1 -> ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
        2 -> ActivityInfo.SCREEN_ORIENTATION_SENSOR_PORTRAIT
        else -> null
    }

    private val saved = mutableStateOf(QuickTexts.decode(prefs.getString("texts", null)))
    var texts: List<String>
        get() = saved.value
        set(value) {
            saved.value = value
            prefs.edit { if (value.isEmpty()) remove("texts") else putString("texts", QuickTexts.encode(value)) }
        }

    private companion object {
        val SPEEDS = floatArrayOf(.6f, 1f, 1.5f, 2.1f)
        val SIZES = floatArrayOf(1f, 1.5f, 2f)
    }
}

/** Commands and phrases typed often. One line each: writing one never runs it. */
internal object QuickTexts {
    const val MOST = 30
    const val LONGEST = 400

    fun clean(text: String): String = text.map { if (it.isISOControl()) ' ' else it }.joinToString("").trim().take(LONGEST)
    fun encode(texts: List<String>): String = texts.joinToString("\n")
    fun decode(text: String?): List<String> =
        text.orEmpty().split('\n').map(::clean).filter { it.isNotEmpty() }.distinct().take(MOST)

    /** The newest goes first. Saving the same text again only moves it. */
    fun add(texts: List<String>, text: String): List<String> {
        val next = clean(text)
        return if (next.isEmpty()) texts else (listOf(next) + (texts - next)).take(MOST)
    }
}
