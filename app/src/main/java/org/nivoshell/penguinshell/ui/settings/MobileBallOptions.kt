// SPDX-License-Identifier: GPL-3.0-or-later
package org.nivoshell.penguinshell.ui.settings

import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.sp
import org.nivoshell.penguinshell.api.TerminalSettings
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
        mobileLinks = fresh.mobileLinks, mobileShadow = fresh.mobileShadow, mobileClock = fresh.mobileClock,
        mobileDrawerStyle = fresh.mobileDrawerStyle, mobileLetterRail = fresh.mobileLetterRail)
}

@Composable
private fun Hint(text: String) = BasicText(text, style = TextStyle(
    color = Color(0xffbbc7dc), fontSize = 13.sp, lineHeight = 18.sp
))

@Composable
internal fun MobileMotionStyle(vm: TerminalViewModel, s: TerminalSettings) {
    BasicText("Cómo se mueven", style = TextStyle(color = Color(0xffeff5ff), fontSize = 15.sp, lineHeight = 20.sp))
    Segments(MotionStyle.entries.map { it.title }, MotionStyle.of(s).ordinal) { choice ->
        vm.updateSettings { MotionStyle.entries[choice].applyTo(it) }
    }
}

@Composable
internal fun MobileBallControls(vm: TerminalViewModel, s: TerminalSettings) {
    MotionSlider("Elasticidad", s.mobileElasticity, ConfigSchema.MOBILE_ELASTICITY,
        if (s.mobileElasticity == 0) "Los iconos son rígidos."
        else "Los iconos se aplastan al acorralarlos contra un borde, se estiran al lanzarlos y tiemblan al chocar.") { amount ->
        vm.updateSettings { it.copy(mobileElasticity = amount) }
    }
    Toggle("Onda al tocar el fondo", s.mobileFieldGestures) { on ->
        vm.updateSettings { it.copy(mobileFieldGestures = on) }
    }
    if (s.mobileFieldGestures) Hint("Un toque corto en un hueco empuja los iconos cercanos. El imán, al mantener pulsado, se elige en Gestos y accesos.")
    Toggle("Líneas entre iconos", s.mobileLinks) { on ->
        vm.updateSettings { it.copy(mobileLinks = on) }
    }
    if (s.mobileLinks) Hint("Une los iconos cercanos del inicio como si fueran los equipos de una red.")
    Toggle("Máxima fluidez", s.mobileSmooth) { on ->
        vm.updateSettings { it.copy(mobileSmooth = on) }
    }
    Hint(if (s.mobileSmooth) "Hasta 120 FPS durante los gestos si tu pantalla lo permite. Baja a 60 si el móvil va justo y en flote lento sigue a 30."
        else "Hasta 60 FPS al moverse y 30 en flote lento.")
}
