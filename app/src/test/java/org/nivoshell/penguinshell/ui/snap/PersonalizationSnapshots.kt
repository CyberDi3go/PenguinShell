// SPDX-License-Identifier: GPL-3.0-or-later
package org.nivoshell.penguinshell.ui.snap

import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.drawable.AdaptiveIconDrawable
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.Drawable
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import app.cash.paparazzi.DeviceConfig
import app.cash.paparazzi.Paparazzi
import org.junit.Rule
import org.junit.Test
import org.nivoshell.penguinshell.api.TerminalSettings
import org.nivoshell.penguinshell.core.HomeGesture
import org.nivoshell.penguinshell.ui.LocalAnimationsEnabled
import org.nivoshell.penguinshell.ui.settings.*

/** Gestures, icon styles, profiles and the grouped landing page. All names are invented. */
class PersonalizationSnapshots {
    @get:Rule val paparazzi = Paparazzi(
        deviceConfig = DeviceConfig.PIXEL_5, theme = "android:Theme.Material.NoActionBar"
    )

    private fun shot(font: Float = 1f, tint: Color = StudioAccent.Mint.color, content: @Composable ColumnScope.() -> Unit) =
        paparazzi.snapshot {
            CompositionLocalProvider(LocalAnimationsEnabled provides false, LocalInspectionMode provides true,
                LocalTint provides tint, LocalDensity provides Density(LocalDensity.current.density, font)) {
                Column(Modifier.fillMaxSize().background(Color(0xff080e19)).padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp), content = content)
            }
        }

    @Test fun landing() = shot {
        val s = TerminalSettings(favorites = List(5) { "org.example.a$it" })
        SectionGroups(StudioSearch.results("", true, null),
            { StudioSummary.of(it, s, "Laguna", "Menta", "Trabajo") }) {}
    }

    @Test fun gestures() = shot {
        Glass { SectionTitle("Gestos y accesos"); GestureOptions(TerminalSettings(mobileSwipeUp = "terminal"), HomeGesture.DoubleTap) {} }
    }

    @Test fun gesturesWithLargeText() = shot(1.7f) {
        Glass { GestureOptions(TerminalSettings()) {} }
    }

    @Test fun iconOptions() = shot(tint = StudioAccent.Lime.color) {
        Glass { SectionTitle("Iconos"); IconStyleOptions(TerminalSettings(mobileTintIcons = true)) {} }
        PackList(listOf(IconPackChoice("org.example.lines", "Líneas"), IconPackChoice("org.example.paper", "Papel")), "org.example.lines") {}
        PackList(emptyList(), "") {}
    }

    @Test fun profiles() {
        val look = StudioStyle.factory
        val s = TerminalSettings()
        val saved = listOf("Trabajo", "Guardia de noche").map { LauncherProfile.of(it, s, look) }
        shot {
            Glass { ProfileList(saved, "Trabajo", s.copy(mobileGravity = true), look, false, {}, {}, {}) }
        }
    }

    @Test fun importing() = shot {
        ImportSummary(SettingsFile.Summary(12, 1, mapOf("ll" to "ls -la", "web" to "ssh ana@web.example.org"), 2, 1))
    }

    @Test fun oneColorIcons() {
        fun dot(color: Int, scale: Float) = object : Drawable() {
            private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { this.color = color }
            override fun draw(canvas: Canvas) = canvas.drawCircle(bounds.exactCenterX(), bounds.exactCenterY(), bounds.width() * scale, paint)
            override fun setAlpha(alpha: Int) = Unit
            override fun setColorFilter(filter: android.graphics.ColorFilter?) = Unit
            @Deprecated("Deprecated in Java") override fun getOpacity() = android.graphics.PixelFormat.TRANSLUCENT
        }
        val mask = Class.forName("android.graphics.drawable.AdaptiveIconDrawable_Delegate").getField("sPath")
        val previous = mask.get(null)
        mask.set(null, "M 0 0 H 100 V 100 H 0 Z")
        val icons = try { listOf(
            AdaptiveIconDrawable(ColorDrawable(-1), dot(0xffd33b2c.toInt(), .2f)),
            AdaptiveIconDrawable(ColorDrawable(0xff172a4d.toInt()), dot(0xfff2c14e.toInt(), .2f)),
            AdaptiveIconDrawable(ColorDrawable(0xff39a66a.toInt()), dot(-1, .2f)),
            dot(0xff7b4bd6.toInt(), .33f)
        ) } finally { mask.set(null, previous) }
        shot {
            for (tint in listOf(null, StudioAccent.Mint, StudioAccent.Peach, StudioAccent.Indigo)) {
                val renderer = MobileIconRenderer(216, false, tint?.color?.toArgb())
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    for (icon in icons) Image(renderer.render(icon).asImageBitmap(), null, Modifier.size(76.dp))
                }
            }
        }
    }
}
