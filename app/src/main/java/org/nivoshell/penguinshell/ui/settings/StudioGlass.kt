// SPDX-License-Identifier: GPL-3.0-or-later
package org.nivoshell.penguinshell.ui.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.*
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.layout.SubcomposeLayout
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** One set of colors for every glass surface of the launcher. */
internal object GlassInk {
    val text = Color(0xfff3f5ff)
    val soft = Color(0xffbbc7dc)
    val night = Color(0xff080e19)
    val well = Color(0x73040911)
    val line = Color.White.copy(alpha = .13f)
    val alert = Color(0xffffb3ac)
    val caution = Color(0xffffd6a1)
}

/**
 * How much of the background the panels let through. The veil keeps white text at 4.5:1 or
 * more over a fully white photo, and the cards add a second layer for the smaller text.
 */
internal enum class GlassTone(val title: String, val veil: Float, val card: Float) {
    Dense("Densa", .84f, .82f), Medium("Media", .72f, .66f), Clear("Clara", .62f, .54f);

    companion object {
        fun of(level: Int) = entries[level.coerceIn(entries.indices)]
    }
}

internal val LocalGlassTone = staticCompositionLocalOf { GlassTone.Medium }

internal val paneShape = RoundedCornerShape(24.dp)
internal val chipShape = RoundedCornerShape(18.dp)
private val rim = Brush.verticalGradient(listOf(Color(0x4dffffff), Color(0x14ffffff), Color(0x0fffffff)))

/** A pane does not blur by itself. The blurred screen is behind the whole panel, once. */
@Composable
internal fun Modifier.pane(shape: Shape = paneShape, tint: Color? = null): Modifier {
    val alpha = LocalGlassTone.current.card
    val fill = remember(alpha, tint) {
        val top = Color(0xff2b3b52)
        val base = Color(0xff121c2b)
        Brush.linearGradient(listOf(
            (tint?.let { lerp(top, it, .26f) } ?: top).copy(alpha = alpha),
            (tint?.let { lerp(base, it, .08f) } ?: base).copy(alpha = (alpha + .06f).coerceAtMost(1f))
        ))
    }
    return clip(shape).background(fill).drawWithCache {
        val shine = Brush.radialGradient(listOf(Color(0x17ffffff), Color.Transparent),
            Offset(size.width * .16f, 0f), (size.width * .62f).coerceAtLeast(1f))
        onDrawBehind { drawRect(shine) }
    }.border(1.dp, rim, shape)
}

/** Colored light behind the panes. It moves a little with the page, only while drawing. */
@Composable
internal fun Ambience(accent: Color, second: Color, scroll: () -> Int) {
    Spacer(Modifier.fillMaxSize().clipToBounds().drawWithCache {
        val radius = (size.minDimension * .95f).coerceAtLeast(1f)
        fun glow(color: Color, alpha: Float, x: Float, y: Float, r: Float) = Brush.radialGradient(
            0f to color.copy(alpha = alpha), .45f to color.copy(alpha = alpha * .42f), 1f to color.copy(alpha = 0f),
            center = Offset(size.width * x, size.height * y), radius = radius * r
        )
        val top = glow(accent, .30f, .92f, .02f, 1f)
        val side = glow(second, .22f, -.04f, .46f, .95f)
        val low = glow(lerp(accent, Color(0xff7a5cff), .55f), .20f, .84f, .93f, 1f)
        onDrawBehind {
            val shift = (scroll() * .06f).coerceAtMost(size.height * .12f)
            translate(top = -shift) { drawRect(top, topLeft = Offset(0f, shift)) }
            translate(top = -shift * 1.6f) {
                drawRect(side, topLeft = Offset(0f, shift * 1.6f))
                drawRect(low, topLeft = Offset(0f, shift * 1.6f))
            }
        }
    })
}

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
                    drawRect(GlassInk.night, alpha = lift * if (frosted) .46f else .97f)
                    drawLine(Color.White, Offset(0f, size.height), Offset(size.width, size.height),
                        1.dp.toPx(), alpha = .14f * lift)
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
