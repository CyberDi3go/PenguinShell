// SPDX-License-Identifier: GPL-3.0-or-later
package org.nivoshell.penguinshell.ui.settings

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import org.nivoshell.penguinshell.api.TerminalSettings
import org.nivoshell.penguinshell.ui.LocalAnimationsEnabled
import org.nivoshell.penguinshell.ui.mobile.Links

/** Two saved keys: whether there are connections and how they look. A null [token] is the first. */
internal enum class ConnectionStyle(val title: String, val token: String?) {
    Line("Línea", "line"), Energy("Energía", "energy"), Elastic("Goma", "elastic"),
    Dots("Puntos", "dots"), Stars("Constelación", "stars"), None("Ninguna", null);

    fun applyTo(s: TerminalSettings) = if (token == null) s.copy(mobileLinks = false) else s.copy(mobileLinks = true, mobileLinkStyle = token)

    companion object {
        fun of(s: TerminalSettings) = if (!s.mobileLinks) None else entries.firstOrNull { it.token == s.mobileLinkStyle } ?: Line
    }
}

/** Every style moves in its own tile, drawn by the same code as the touch home. */
@Composable
internal fun ConnectionOptions(s: TerminalSettings, change: ((TerminalSettings) -> TerminalSettings) -> Unit) {
    val accent = LocalTint.current
    val chosen = ConnectionStyle.of(s)
    val moving = LocalAnimationsEnabled.current && !LocalInspectionMode.current && LocalWindowInfo.current.isWindowFocused
    var visible by remember { mutableStateOf(false) }
    val time = remember { mutableDoubleStateOf(2.0) }
    LaunchedEffect(moving && visible) {
        if (!moving || !visible) return@LaunchedEffect
        var last = withFrameNanos { it }
        while (true) withFrameNanos { now ->
            time.doubleValue += ((now - last) * 1e-9).coerceIn(.0, .1)
            last = now
        }
    }
    BoxWithConstraints(Modifier.fillMaxWidth().onGloballyPositioned { visible = it.boundsInWindow().height > 0f }) {
        val columns = if (maxWidth < 300.dp * LocalDensity.current.fontScale) 2 else 3
        Column(Modifier.selectableGroup(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            for (row in ConnectionStyle.entries.chunked(columns)) Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                for (style in row) ConnectionTile(style, style == chosen, accent, { time.doubleValue }, Modifier.weight(1f)) { change(style::applyTo) }
            }
        }
    }
}

@Composable
private fun ConnectionTile(style: ConnectionStyle, chosen: Boolean, accent: Color, time: () -> Double, modifier: Modifier, pick: () -> Unit) {
    val shape = RoundedCornerShape(18.dp)
    val density = LocalDensity.current.density
    val links = remember(style, accent, density) {
        style.token?.let { Links(density).apply { setStyle(Links.of(it)); tint(accent.toArgb()) } }
    }
    Column(modifier.pressBounce(depth = .035f).clip(shape).background(GlassInk.well)
        .border(1.5.dp, if (chosen) GlassInk.text else Color.Transparent, shape)
        .studioFocus(shape).hand().selectable(chosen, role = Role.RadioButton, onClick = pick),
        horizontalAlignment = Alignment.CenterHorizontally) {
        Canvas(Modifier.fillMaxWidth().height(72.dp)) {
            val r = 9.dp.toPx()
            val now = time()
            val drift = 3.dp.toPx() * kotlin.math.sin(now * .9 + style.ordinal).toFloat()
            val a = Offset(size.width * .2f, size.height * .60f + drift)
            val b = Offset(size.width * .8f, size.height * .42f - drift)
            val way = (b - a) / (b - a).getDistance()
            val from = a + way * r
            val to = b - way * r
            if (links != null) drawIntoCanvas { links.draw(it.nativeCanvas, from.x, from.y, to.x, to.y, .9f, 0f, now, 1) }
            for (spot in arrayOf(a, b)) drawCircle(Brush.radialGradient(listOf(Color(0xfff4f7fc), Color(0xff8f9bb0)),
                spot - Offset(r * .35f, r * .5f), r * 1.8f), r, spot)
        }
        Type(style.title, 13, if (chosen) GlassInk.text else GlassInk.soft, FontWeight.Medium, Modifier.padding(bottom = 10.dp))
    }
}
