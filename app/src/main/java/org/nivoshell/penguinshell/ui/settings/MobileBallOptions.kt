// SPDX-License-Identifier: GPL-3.0-or-later
package org.nivoshell.penguinshell.ui.settings

import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.sp
import org.nivoshell.penguinshell.api.TerminalSettings
import org.nivoshell.penguinshell.core.HomeGesture
import org.nivoshell.penguinshell.data.ConfigSchema
import org.nivoshell.penguinshell.ui.TerminalViewModel
import org.nivoshell.penguinshell.ui.mobile.Flow

internal fun mobileFormation(layout: String): Int = when (layout) {
    "order" -> Flow.ORDER
    "orbit" -> Flow.ORBIT
    else -> Flow.FREE
}

/** Four choices for the user. Gravity keeps its own key, so older backups still work. */
internal enum class MotionStyle(val title: String, val gravity: Boolean, val layout: String) {
    Float("Flotar", false, "free"),
    Gravity("Gravedad", true, "free"),
    Order("Orden", false, "order"),
    Orbit("Órbita", false, "orbit");

    fun applyTo(s: TerminalSettings) = s.copy(mobileGravity = gravity, mobileLayout = layout)

    companion object {
        fun of(s: TerminalSettings) = if (s.mobileGravity) Gravity
            else entries.firstOrNull { !it.gravity && it.layout == s.mobileLayout } ?: Float
    }
}

internal fun TerminalSettings.withDefaultBalls(): TerminalSettings {
    val fresh = TerminalSettings()
    return copy(mobileLayout = fresh.mobileLayout, mobileElasticity = fresh.mobileElasticity,
        mobileSmooth = fresh.mobileSmooth, mobileFieldGestures = fresh.mobileFieldGestures,
        mobileLinks = fresh.mobileLinks, mobileLively = fresh.mobileLively, mobileShadow = fresh.mobileShadow, mobileClock = fresh.mobileClock,
        mobileDrawerStyle = fresh.mobileDrawerStyle, mobileLetterRail = fresh.mobileLetterRail)
}

@Composable
internal fun MobileMotionStyle(vm: TerminalViewModel, s: TerminalSettings) {
    SectionTitle("Cómo se mueven")
    Segments(MotionStyle.entries.map { it.title }, MotionStyle.of(s).ordinal) { choice ->
        vm.updateSettings { MotionStyle.entries[choice].applyTo(it) }
    }
}

@Composable
internal fun MobileBallControls(vm: TerminalViewModel, s: TerminalSettings) {
    MotionSlider("Elasticidad", s.mobileElasticity, ConfigSchema.MOBILE_ELASTICITY,
        if (s.mobileElasticity == 0) "Rígidos."
        else "Se aplastan contra los bordes, se estiran al lanzarlos y tiemblan al chocar.") { amount ->
        vm.updateSettings { it.copy(mobileElasticity = amount) }
    }
    Toggle("Onda al tocar el fondo", s.mobileFieldGestures, "Un toque en un hueco empuja los iconos cercanos.") { on ->
        vm.updateSettings { it.copy(mobileFieldGestures = on) }
    }
    Toggle("Líneas entre iconos", s.mobileLinks, "Une los cercanos como los equipos de una red.") { on ->
        vm.updateSettings { it.copy(mobileLinks = on) }
    }
    Toggle("Máxima fluidez", s.mobileSmooth, if (s.mobileSmooth) "Hasta 120 FPS si tu pantalla lo permite. Baja solo si el móvil va justo." else "Hasta 60 FPS al moverse.") { on ->
        vm.updateSettings { it.copy(mobileSmooth = on) }
    }
}

/** Touch home only. Shared options such as animations and the terminal stay as they are. */
internal fun TerminalSettings.withDefaultMobile(): TerminalSettings {
    val fresh = TerminalSettings()
    return HomeGesture.entries.fold(this) { s, gesture -> gesture.write(s, gesture.read(fresh)) }.copy(
        mobileTintIcons = fresh.mobileTintIcons, mobileIconPack = fresh.mobileIconPack,
        mobileIconSize = fresh.mobileIconSize, mobileGravity = fresh.mobileGravity,
        mobileAutoRotate = fresh.mobileAutoRotate, mobilePauseOnSaver = fresh.mobilePauseOnSaver,
        mobileMinimalIcons = fresh.mobileMinimalIcons, mobileIntensity = fresh.mobileIntensity,
        mobileShakeSensitivity = fresh.mobileShakeSensitivity,
        mobileStatusBar = fresh.mobileStatusBar, mobileCollisionHaptics = fresh.mobileCollisionHaptics,
        mobileCollisionSound = fresh.mobileCollisionSound,
        mobileMotionLight = fresh.mobileMotionLight, mobileDrawerButton = fresh.mobileDrawerButton,
        mobileSearchButton = fresh.mobileSearchButton, mobileReduceFps = fresh.mobileReduceFps
    ).withDefaultBalls()
}
