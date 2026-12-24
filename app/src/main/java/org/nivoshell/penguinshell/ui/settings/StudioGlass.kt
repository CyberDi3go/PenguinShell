// SPDX-License-Identifier: GPL-3.0-or-later
package org.nivoshell.penguinshell.ui.settings

import androidx.compose.ui.unit.sp
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.semantics.Role
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.clickable
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.*
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.layout.SubcomposeLayout
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** One set of colors for every glass surface of the launcher. */
internal object GlassInk {
    val text = Color(0xfff1f3f8)
    val soft = Color(0xffafb7c5)
    val night = Color(0xff0a0c11)
    val well = Color.White.copy(alpha = .06f)
    val line = Color.White.copy(alpha = .08f)
    /** The chosen option. Color is kept for switches, sliders and the main action. */
    val chosen = Color.White.copy(alpha = .14f)
    val alert = Color(0xffffb3ac)
    val caution = Color(0xffffd6a1)
}

/**
 * How much of the background the panels let through. The veil keeps white text at 4.5:1 or
 * more over a fully white photo, and the cards add a second layer for the smaller text.
 */
internal enum class GlassTone(val title: String, val veil: Float, val card: Float) {
    Dense("Densa", .92f, .8f), Medium("Media", .82f, .64f), Clear("Clara", .7f, .54f);

    companion object {
        fun of(level: Int) = entries[level.coerceIn(entries.indices)]
    }
}

internal val LocalGlassTone = staticCompositionLocalOf { GlassTone.Medium }

internal val paneShape = RoundedCornerShape(22.dp)
internal val chipShape = RoundedCornerShape(16.dp)
internal val sheetShape = RoundedCornerShape(26.dp)
private val card = Color(0xff181c24)

/** The dim light between the blurred page and a floating sheet. */
internal val GlassScrim = GlassInk.night.copy(alpha = .5f)

/** True where the page behind a sheet is out of focus. Without blur the glass is nearly opaque. */
internal val LocalFrost = staticCompositionLocalOf { false }

/** One floating sheet for menus, search, groups, dialogs and panels: the cards of the settings, a little thicker. */
@Composable
internal fun Modifier.sheet(shape: Shape = sheetShape, frosted: Boolean = LocalFrost.current, transform: GraphicsLayerScope.() -> Unit = {}): Modifier {
    val fill = card.copy(alpha = if (frosted) LocalGlassTone.current.card + .12f else .98f)
    return graphicsLayer {
        this.shape = shape
        clip = true
        transform()
    }.background(fill)
}

/**
 * The same sheet in the colors of a terminal theme. Dark themes get the tone of the settings
 * with a touch of their own background, and light themes keep their light paper.
 */
@Composable
internal fun Modifier.themeSheet(background: Color, shape: Shape = sheetShape, frosted: Boolean = LocalFrost.current): Modifier {
    val fill = if (background.luminance() < .16f) Color.White.copy(alpha = .05f).compositeOver(lerp(card, background, .25f)) else lerp(background, Color.White, .4f)
    return clip(shape).background(fill.copy(alpha = if (frosted) .90f else 1f))
}

/** A whole page over the blurred terminal: the veil of the settings, in the tone of the theme. */
@Composable
internal fun themeVeil(background: Color): Color =
    if (!LocalFrost.current) background
    else if (background.luminance() < .16f) lerp(GlassInk.night, background, .4f).copy(alpha = LocalGlassTone.current.veil)
    else background.copy(alpha = maxOf(.88f, LocalGlassTone.current.veil))

/** The buttons of those sheets. Color marks the main action and the dangerous one. */
@Composable
internal fun SheetButton(label: String, color: Color, onClick: () -> Unit, modifier: Modifier = Modifier, strong: Boolean = false) {
    BasicText(label, modifier.pressBounce().clip(chipShape).background(color.copy(alpha = if (strong) .20f else .10f))
        .studioFocus(chipShape, color)
        .clickable(role = Role.Button, onClick = onClick)
        .heightIn(min = 48.dp).padding(horizontal = 18.dp, vertical = 14.dp),
        style = TextStyle(color = color, fontSize = 15.sp, textAlign = TextAlign.Center,
            fontWeight = if (strong) FontWeight.SemiBold else FontWeight.Medium))
}

/** A flat card. It does not blur by itself. The blurred screen is behind the whole panel, once. */
@Composable
internal fun Modifier.pane(shape: Shape = paneShape): Modifier =
    clip(shape).background(card.copy(alpha = LocalGlassTone.current.card))

/**
 * A fixed bar with the page sliding under it. With [frosted] the bar shows the page itself
 * out of focus. The page is recorded once per frame and nothing is read back from the screen.
 */
@Composable
internal fun GlassFrame(
    frosted: Boolean, scroll: () -> Int, modifier: Modifier = Modifier,
    bar: @Composable () -> Unit, page: @Composable (top: Dp) -> Unit
) {
    val layer = androidx.compose.ui.graphics.rememberGraphicsLayer()
    var barHeight by remember { mutableIntStateOf(0) }
    SubcomposeLayout(modifier.clipToBounds()) { constraints ->
        val loose = constraints.copy(minWidth = 0, minHeight = 0)
        val header = subcompose("bar") {
            Box {
                Box(Modifier.matchParentSize().drawBehind {
                    // Fades in over the first pixels of scroll, so a page at rest has no visible bar.
                    val lift = (scroll() / 24.dp.toPx()).coerceIn(0f, 1f)
                    drawRect(GlassInk.night, alpha = lift * if (frosted) .6f else .97f)
                    drawLine(Color.White, Offset(0f, size.height), Offset(size.width, size.height),
                        1.dp.toPx(), alpha = .06f * lift)
                })
                if (frosted) Box(Modifier.matchParentSize().clipToBounds()
                    .blur(18.dp, BlurredEdgeTreatment.Rectangle).drawBehind {
                        if (scroll() > 0) drawLayer(layer)
                    })
                bar()
            }
        }.map { it.measure(loose) }
        val height = header.maxOfOrNull { it.height } ?: 0
        barHeight = height
        val body = subcompose("page") {
            Box(Modifier.fillMaxSize().drawWithContent {
                if (frosted) layer.record { this@drawWithContent.drawContent() }
                clipRect(top = barHeight.toFloat()) {
                    if (frosted) drawLayer(layer) else this@drawWithContent.drawContent()
                }
            }, contentAlignment = Alignment.TopCenter) { page(height.toDp()) }
        }.map { it.measure(constraints) }
        layout(constraints.maxWidth, constraints.maxHeight) {
            body.forEach { it.place(0, 0) }
            header.forEach { it.place(0, 0) }
        }
    }
}
