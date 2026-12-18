// SPDX-License-Identifier: GPL-3.0-or-later
package org.nivoshell.penguinshell.ui.settings

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.nivoshell.penguinshell.core.AppMatcher

internal object StudioStart {
    const val TITLE = "Inicio predeterminado"
    const val TERMINAL = "Terminal"
    const val DESKTOP = "Interfaz Xfce"

    private val keywords by lazy {
        listOf(
            TITLE, TERMINAL, DESKTOP, "modo móvil", "abrir móvil",
            "al abrir PenguinShell", "pantalla de inicio", "inicio automático", "botón de inicio", "home", "modo de inicio",
            "arranque", "abrir por defecto", "por defecto", "predeterminado", "predeterminada",
            "modo predeterminado", "modo por defecto", "modo terminal", "modo interfaz",
            "iniciar en xfce", "iniciar en terminal", "iniciar en interfaz", "interfaz gráfica",
            "terminal predeterminada", "interfaz predeterminada", "launcher", "escritorio", "xfce"
        ).map(AppMatcher::norm)
    }

    fun matches(query: String): Boolean {
        val q = AppMatcher.norm(query)
        return q.isEmpty() || (q.length >= 2 && keywords.any { it.startsWith(q) })
    }

    // When search also offers an immediate launch, show it inside the selector only.
    fun showDesktopAction(selected: Boolean, shortcut: DesktopShortcut?) =
        if (shortcut == null) selected else shortcut == DesktopShortcut.Open
}

/**
 * Choosing an option only saves the next launch mode. Opening the desktop is
 * deliberately a separate action so changing the default never starts Debian.
 */
@Composable
internal fun StartupPicker(
    selected: StartMode,
    accent: Color,
    panel: Color,
    text: Color,
    onSelect: (StartMode) -> Unit
) {
    BoxWithConstraints(
        Modifier.fillMaxWidth()
            .background(panel.copy(alpha = .78f), RoundedCornerShape(20.dp))
            .padding(4.dp)
            .selectableGroup()
    ) {
        // Stack at increased font scales and on narrow split-screen windows.
        val horizontal = maxWidth >= (124 + 168 * LocalDensity.current.fontScale).dp
        val choiceShape = RoundedCornerShape(15.dp)
        @Composable
        fun Choice(value: StartMode, modifier: Modifier) {
            val chosen = selected == value
            val ink = if (chosen) accent else text.copy(alpha = .84f)
            Row(
                modifier.clip(choiceShape)
                    .background(if (chosen) accent.copy(alpha = .155f) else Color.Transparent)
                    .then(if (chosen) Modifier.border(1.dp, accent.copy(alpha = .35f), choiceShape) else Modifier)
                    .studioFocus(choiceShape, accent)
                    .pointerHoverIcon(PointerIcon.Hand)
                    .selectable(selected = chosen, role = Role.RadioButton) { onSelect(value) }
                    .heightIn(min = 48.dp)
                    .padding(horizontal = if (horizontal) 8.dp else 14.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp, if (horizontal) Alignment.CenterHorizontally else Alignment.Start)
            ) {
                Canvas(Modifier.size(18.dp)) {
                    val radius = size.minDimension / 2
                    drawCircle(ink, radius * .88f, style = Stroke(radius * .19f))
                    if (chosen) drawCircle(ink, radius * .48f)
                }
                BasicText(
                    value.title,
                    style = TextStyle(
                        color = ink, fontSize = 14.sp, lineHeight = 19.sp, fontWeight = if (chosen) FontWeight.Bold else FontWeight.Medium
                    )
                )
            }
        }
        if (horizontal) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                Choice(StartMode.TERMINAL, Modifier.weight(1.16f))
                Choice(StartMode.MOBILE, Modifier.weight(1f))
                Choice(StartMode.XFCE, Modifier.weight(.9f))
            }
        } else {
            Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Choice(StartMode.TERMINAL, Modifier.fillMaxWidth())
                Choice(StartMode.MOBILE, Modifier.fillMaxWidth())
                Choice(StartMode.XFCE, Modifier.fillMaxWidth())
            }
        }
    }
}
