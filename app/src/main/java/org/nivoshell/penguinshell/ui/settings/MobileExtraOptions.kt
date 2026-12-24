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

@Composable
private fun Hint(text: String) = BasicText(text, style = TextStyle(
    color = PanelQuiet, fontSize = 13.sp, lineHeight = 18.sp
))

/** App drawer: balls or names, and the letters at its side. */
@Composable
internal fun MobileDrawerOptions(vm: TerminalViewModel, s: TerminalSettings) {
    BasicText("Cajón de aplicaciones", style = TextStyle(color = Color(0xffeff5ff), fontSize = 15.sp, lineHeight = 20.sp))
    Segments(listOf("Bolitas", "Con nombres"), ConfigSchema.DRAWER_STYLES.indexOf(s.mobileDrawerStyle).coerceAtLeast(0)) { i ->
        vm.updateSettings { it.copy(mobileDrawerStyle = ConfigSchema.DRAWER_STYLES[i]) }
    }
    Hint(if (s.mobileDrawerStyle == "names") "Una cuadrícula ordenada con el nombre de cada app y tus grupos arriba."
        else "Todas las apps flotan como en el inicio. El nombre aparece al mantener el dedo.")
    Toggle("Letras para saltar", s.mobileLetterRail) { on -> vm.updateSettings { it.copy(mobileLetterRail = on) } }
    if (s.mobileLetterRail) Hint("Desliza el dedo por el borde derecho del cajón para ir a una letra.")
}

/** What Home shows besides the icons. */
@Composable
internal fun MobileSceneOptions(vm: TerminalViewModel, s: TerminalSettings) {
    Toggle("Reloj grande de fondo", s.mobileClock) { on -> vm.updateSettings { it.copy(mobileClock = on) } }
    Toggle("Sombra bajo los iconos", s.mobileShadow) { on -> vm.updateSettings { it.copy(mobileShadow = on) } }
    Hint("Para crear un grupo, mantén pulsada una app y elige «Poner en un grupo».")
}
