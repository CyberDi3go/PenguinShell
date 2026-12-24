// SPDX-License-Identifier: GPL-3.0-or-later
package org.nivoshell.penguinshell.ui.settings

import android.app.WallpaperColors
import android.app.WallpaperManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import androidx.compose.animation.core.*
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import org.nivoshell.penguinshell.ui.LocalAnimationsEnabled
import kotlin.math.roundToInt

/** The movement of every sheet of glass: it arrives with one soft rebound and leaves without it. */
internal object GlassMotion {
    const val IN_MS = 260
    const val OUT_MS = 170
    fun <T> arrive(): FiniteAnimationSpec<T> = spring(dampingRatio = .70f, stiffness = 430f)
    fun <T> leave(): FiniteAnimationSpec<T> = tween(OUT_MS, easing = CubicBezierEasing(.4f, 0f, .8f, .4f))
    fun <T> fade(shown: Boolean): FiniteAnimationSpec<T> = tween(if (shown) IN_MS else OUT_MS, easing = GlassEasing)

    /** What lies behind the glass, from 0 for sharp to 1 for fully out of focus. */
    @Composable
    fun focus(covered: Boolean): State<Float> {
        val amount = animateFloatAsState(if (covered) 1f else 0f,
            if (LocalAnimationsEnabled.current) fade(covered) else snap(), label = "Enfoque")
        val pull = LocalGlassPull.current
        return remember(amount, pull) { derivedStateOf { amount.value * (1f - .6f * pull.floatValue) } }
    }
}

/**
 * Puts the page behind a sheet out of focus and a little closer. The radius moves in steps
 * of 2 dp, so a whole transition builds a handful of effects. At 0 there is no layer at all.
 */
@Composable
internal fun Modifier.depth(level: Int, amount: State<Float>, zoom: Float = .035f): Modifier {
    val used by remember(amount) { derivedStateOf { amount.value > 0f } }
    if (level <= 0 || !used) return this
    val radius = when (level) { 1 -> 10; 2 -> 20; else -> 32 }
    return graphicsLayer {
        val t = amount.value
        scaleX = 1f + zoom * t
        scaleY = scaleX
        clip = true
        if (Build.VERSION.SDK_INT >= 31) {
            val step = (radius * t / 2).roundToInt() * 2.dp.toPx()
            renderEffect = if (step > 0f) BlurEffect(step, step, TileMode.Clamp) else null
        }
    }
}

/**
 * The surface of another mode comes forward and settles, instead of replacing the old one with a cut.
 * Nothing moves when the app starts, nor with the animations off.
 */
@Composable
internal fun Modifier.modeArrival(mode: Any): Modifier {
    val moving = LocalAnimationsEnabled.current
    val first = remember { mode }
    var changed by remember { mutableStateOf(false) }
    if (mode != first) changed = true
    val way = remember(mode) { Animatable(if (changed && moving) 0f else 1f) }
    LaunchedEffect(way) { if (way.value != 1f) way.animateTo(1f, spring(.70f, 300f)) }
    val running by remember(way) { derivedStateOf { way.value != 1f } }
    if (!running) return this
    return graphicsLayer {
        val t = way.value
        scaleX = .92f + .08f * t
        scaleY = scaleX
        alpha = (t * 2f).coerceIn(0f, 1f)
    }
}

/** The three main colors of the wallpaper of Android. Reading them needs no permission, unlike the picture. */
@Composable
internal fun rememberWallpaperColors(): List<Color> {
    val manager = LocalContext.current.applicationContext.let { context ->
        remember(context) { runCatching { WallpaperManager.getInstance(context) }.getOrNull() }
    }
    fun read(colors: WallpaperColors?) = listOfNotNull(colors?.primaryColor, colors?.secondaryColor, colors?.tertiaryColor)
        .map { Color(it.toArgb()) }
    var colors by remember { mutableStateOf(emptyList<Color>()) }
    DisposableEffect(manager) {
        if (manager == null) return@DisposableEffect onDispose { }
        val listener = WallpaperManager.OnColorsChangedListener { next, which ->
            if (which and WallpaperManager.FLAG_SYSTEM != 0) colors = read(next)
        }
        colors = runCatching { read(manager.getWallpaperColors(WallpaperManager.FLAG_SYSTEM)) }.getOrDefault(emptyList())
        runCatching { manager.addOnColorsChangedListener(listener, Handler(Looper.getMainLooper())) }
        onDispose { runCatching { manager.removeOnColorsChangedListener(listener) } }
    }
    return colors
}

/**
 * Stands for a blurred wallpaper of Android. Apps cannot read or filter that picture, and many
 * phones turn off the blur between windows. A blurred photo is little more than its main colors
 * melting into each other, so this paints exactly that. Where the system does blur the wallpaper,
 * [real] leaves this as a light tint over it.
 */
@Composable
internal fun WallpaperHaze(amount: State<Float>, real: Boolean, colors: List<Color> = rememberWallpaperColors()) {
    val used by remember(amount) { derivedStateOf { amount.value > 0f } }
    if (!used) return
    Spacer(Modifier.fillMaxSize().graphicsLayer { alpha = amount.value * if (real) .34f else .95f }.drawWithCache {
        val night = GlassInk.night
        fun tone(i: Int, depth: Float) = lerp(colors.getOrNull(i) ?: colors.firstOrNull() ?: Color(0xff33445c), night, depth)
        val reach = size.maxDimension.coerceAtLeast(1f)
        val wash = Brush.verticalGradient(listOf(tone(0, .30f), tone(0, .48f), tone(1, .44f)))
        fun glow(color: Color, x: Float, y: Float, r: Float) = Brush.radialGradient(
            0f to color, .5f to color.copy(alpha = color.alpha * .45f), 1f to color.copy(alpha = 0f),
            center = Offset(size.width * x, size.height * y), radius = reach * r)
        val first = glow(tone(1, .18f).copy(alpha = .8f), .95f, .16f, .52f)
        val second = glow(tone(2, .16f).copy(alpha = .75f), .02f, .60f, .50f)
        val third = glow(tone(0, .10f).copy(alpha = .55f), .72f, .92f, .46f)
        onDrawBehind {
            drawRect(wash)
            drawRect(first)
            drawRect(second)
            drawRect(third)
        }
    })
}
