// SPDX-License-Identifier: GPL-3.0-or-later
package org.nivoshell.penguinshell.ui.settings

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
private val card = Color(0xff181c24)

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
