// SPDX-License-Identifier: GPL-3.0-or-later
package org.nivoshell.penguinshell.ui.settings

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import org.nivoshell.penguinshell.api.TerminalSettings
import org.nivoshell.penguinshell.data.ConfigSchema
import org.nivoshell.penguinshell.ui.TerminalViewModel

/** App drawer: balls or names, and the letters at its side. */
@Composable
internal fun MobileDrawerOptions(vm: TerminalViewModel, s: TerminalSettings) {
    SectionTitle("Cajón de aplicaciones")
    Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min).selectableGroup(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        listOf("Bolitas", "Con nombres").forEachIndexed { i, title ->
            val style = ConfigSchema.DRAWER_STYLES[i]
            DrawerTile(title, style == "names", s.mobileDrawerStyle == style, s.mobileLetterRail, Modifier.weight(1f).fillMaxHeight()) {
                vm.updateSettings { it.copy(mobileDrawerStyle = style) }
            }
        }
    }
    Type(if (s.mobileDrawerStyle == "names") "Una cuadrícula ordenada con el nombre de cada app y tus grupos arriba."
        else "Todas las apps flotan como en el inicio.", 13, GlassInk.soft)
    Toggle("Letras para saltar", s.mobileLetterRail, "Desliza el dedo por el borde derecho del cajón para ir a una letra.") { on ->
        vm.updateSettings { it.copy(mobileLetterRail = on) }
    }
}

@Composable
private fun DrawerTile(title: String, names: Boolean, chosen: Boolean, letters: Boolean, modifier: Modifier, pick: () -> Unit) {
    val shape = RoundedCornerShape(20.dp)
    Column(modifier.clip(shape).background(GlassInk.well)
        .border(1.5.dp, if (chosen) GlassInk.text else Color.Transparent, shape)
        .studioFocus(shape).hand().selectable(chosen, role = Role.RadioButton, onClick = pick)) {
        Canvas(Modifier.fillMaxWidth().height(104.dp)) {
            val inks = listOf(GlassInk.soft, GlassInk.soft.copy(alpha = .7f), GlassInk.soft.copy(alpha = .45f))
            val u = 1.dp.toPx()
            val right = if (letters) size.width - 18 * u else size.width
            if (names) {
                for (row in 0..1) for (column in 0..2) {
                    val x = right * (column + .5f) / 3
                    val y = (30 + row * 42) * u
                    drawCircle(inks[(row + column) % 3], 10 * u, Offset(x, y))
                    drawRoundRect(GlassInk.soft.copy(alpha = .4f), Offset(x - 11 * u, y + 15 * u), Size(22 * u, 4 * u), CornerRadius(2 * u))
                }
            } else {
                val spots = listOf(.18f to .3f, .47f to .22f, .8f to .36f, .3f to .66f, .62f to .6f, .87f to .78f, .1f to .82f, .5f to .88f)
                spots.forEachIndexed { i, (x, y) ->
                    drawCircle(inks[i % 3], 10 * u, Offset((x * right).coerceIn(12 * u, right - 12 * u), y * size.height))
                }
            }
            if (letters) for (i in 0..7) drawCircle(GlassInk.soft.copy(alpha = if (i == 3) 1f else .4f), (if (i == 3) 3f else 1.6f) * u,
                Offset(size.width - 11 * u, (17 + i * 10) * u))
        }
        Row(Modifier.fillMaxWidth().heightIn(min = 40.dp).padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically) {
            Type(title, 14, if (chosen) GlassInk.text else GlassInk.soft, FontWeight.Medium, Modifier.weight(1f))
        }
    }
}

/** What Home shows besides the icons. */
@Composable
internal fun MobileSceneOptions(vm: TerminalViewModel, s: TerminalSettings) {
    SectionTitle("En el inicio")
    Toggle("Reloj grande de fondo", s.mobileClock, "Los iconos rebotan en él.") { on -> vm.updateSettings { it.copy(mobileClock = on) } }
    Toggle("Sombra bajo los iconos", s.mobileShadow) { on -> vm.updateSettings { it.copy(mobileShadow = on) } }
}
