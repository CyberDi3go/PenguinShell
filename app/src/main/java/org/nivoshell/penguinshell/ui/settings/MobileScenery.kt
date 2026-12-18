// SPDX-License-Identifier: GPL-3.0-or-later
package org.nivoshell.penguinshell.ui.settings

import android.os.SystemClock
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalWindowInfo
import kotlinx.coroutines.delay
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/** Persistent IDs are independent of display order. 0–2 belong to the original sources. */
internal enum class MobileScene(val source: Int, val title: String, val detail: String) {
    Mist(10, "Niebla", "Luz de jade sobre un fondo oscuro y difuminado."),
    Dunes(11, "Dunas", "Un sol de cobre entre dunas al atardecer."),
    Orbit(12, "Órbita", "Una luna de hielo sobre el horizonte nocturno."),
    Aurora(13, "Aurora", "Luces suaves en movimiento. Se detienen con el ahorro de batería.");

    companion object {
        fun from(source: Int) = entries.firstOrNull { it.source == source }
    }
}

internal object AuroraDrift {
    // At most ten updates per second, even on high refresh displays. The
    // widest movement in one step is below 0.25% of the screen width.
    const val STEP_MS = 100L
    const val PERIOD_MS = 84_000L

    fun phase(elapsed: Long): Double = (elapsed % PERIOD_MS) * (2 * PI / PERIOD_MS)

    fun teal(phase: Double) = Offset(
        .21f + .17f * sin(phase).toFloat(),
        .24f + .14f * cos(phase * 2).toFloat()
    )
    fun violet(phase: Double) = Offset(
        .77f + .16f * cos(phase * 2).toFloat(),
        .67f + .19f * sin(phase).toFloat()
    )
    fun blue(phase: Double) = Offset(
        .46f - .14f * sin(phase * 2).toFloat(),
        .49f + .08f * cos(phase * 3).toFloat()
    )
}

/** A soft light has a flat centre and fades out before its bounding box.
 * Cached stops approximate a blurred spot without filtering a full-size layer. */
private class SoftLight(tint: Color, val radius: Float) {
    val brush = Brush.radialGradient(
        0f to tint, .18f to tint.copy(alpha = tint.alpha * .92f),
        .42f to tint.copy(alpha = tint.alpha * .57f),
        .68f to tint.copy(alpha = tint.alpha * .19f),
        .86f to tint.copy(alpha = tint.alpha * .04f),
        1f to tint.copy(alpha = 0f),
        center = Offset(radius, radius), radius = radius,
    )
    val extent = Size(2 * radius, 2 * radius)
}

private fun DrawScope.light(glow: SoftLight, at: Offset) {
    translate(size.width * at.x - glow.radius, size.height * at.y - glow.radius) {
        drawRect(glow.brush, size = glow.extent)
    }
}

/**
 * Only the live, visible Home grants motion. It already monitors lifecycle,
 * power saving and reduced motion. Thumbnails never subscribe to the clock.
 * Reading time in the drawing layer avoids recomposing the controls or icons.
 */
@Composable
internal fun MobileScenery(scene: MobileScene, active: Boolean = false) {
    val elapsed = remember(scene) { mutableLongStateOf(0L) }
    if (scene == MobileScene.Aurora && active && LocalWindowInfo.current.isWindowFocused) {
        LaunchedEffect(elapsed) {
            val origin = SystemClock.uptimeMillis() - elapsed.longValue
            while (true) {
                delay(AuroraDrift.STEP_MS)
                elapsed.longValue = SystemClock.uptimeMillis() - origin
            }
        }
    }

    Spacer(Modifier.fillMaxSize().graphicsLayer { clip = true }.drawWithCache {
        val w = size.width.coerceAtLeast(1f)
        val h = size.height.coerceAtLeast(1f)
        val unit = minOf(w, h)
        val span = unit * .55f + maxOf(w, h) * .45f
        when (scene) {
            MobileScene.Mist -> {
                val sky = Brush.verticalGradient(
                    0f to Color(0xff06101b), .61f to Color(0xff204949), 1f to Color(0xff061115)
                )
                val jade = SoftLight(Color(0x9268c8a9), span * .79f)
                val mist = SoftLight(Color(0x936a8da4), span * .66f)
                val shadow = SoftLight(Color(0xf2030a14), span * .93f)
                onDrawBehind {
                    drawRect(sky)
                    light(mist, Offset(.05f, .29f))
                    light(jade, Offset(.92f, .55f))
                    light(shadow, Offset(.07f, .83f))
                }
            }
            MobileScene.Dunes -> {
                val sky = Brush.verticalGradient(
                    0f to Color(0xff100f22), .32f to Color(0xff583240),
                    .62f to Color(0xffcf7354), 1f to Color(0xff331d29)
                )
                val sun = Offset(.34f * w, .415f * h)
                val halo = SoftLight(Color(0x8cffa66b), span * .43f)
                val far = Path().apply {
                    moveTo(0f, .56f * h)
                    cubicTo(.46f * w, .63f * h, .67f * w, .41f * h, w, .45f * h)
                    lineTo(w, h)
                    lineTo(0f, h)
                    close()
                }
                val near = Path().apply {
                    moveTo(0f, .52f * h)
                    cubicTo(.42f * w, .53f * h, .57f * w, .79f * h, w, .64f * h)
                    lineTo(w, h)
                    lineTo(0f, h)
                    close()
                }
                val sienna = Brush.linearGradient(
                    listOf(Color(0xff9f5044), Color(0xff331d31)),
                    Offset(w * .5f, h * .43f), Offset(w * .65f, h * .72f)
                )
                val earth = Brush.verticalGradient(
                    listOf(Color(0xff472337), Color(0xff150f20), Color(0xff080811)),
                    startY = h * .52f, endY = h
                )
                onDrawBehind {
                    drawRect(sky)
                    light(halo, Offset(.34f, .415f))
                    drawCircle(Color(0xffffd09a), unit * .082f, sun)
                    drawPath(far, sienna)
                    drawPath(near, earth)
                }
            }
            MobileScene.Orbit -> {
                val center = Offset(w * .78f, h * .72f)
                val radius = minOf(span * .375f, unit * .66f)
                val glow = SoftLight(Color(0x803768d4), radius * 1.65f)
                val planet = Brush.radialGradient(
                    0f to Color(0xff040712), .74f to Color(0xff040815),
                    .92f to Color(0xff081836), .993f to Color(0xff225399),
                    1f to Color(0xffaddbff), center = center, radius = radius
                )
                val line = Stroke((unit * .0014f).coerceAtLeast(1f))
                val orbit = radius * 1.29f
                val moon = center - Offset(.8f * orbit, .6f * orbit)
                onDrawBehind {
                    drawRect(Color(0xff030610))
                    light(glow, Offset(.78f, .72f))
                    drawCircle(planet, radius, center)
                    drawCircle(Color(0x635f89c8), orbit, center, style = line)
                    drawCircle(Color(0xffc7e9fd), unit * .021f, moon)
                }
            }
            MobileScene.Aurora -> {
                val teal = SoftLight(Color(0xac18bbb2), span * .65f)
                val violet = SoftLight(Color(0xad9d48d6), span * .70f)
                val blue = SoftLight(Color(0x98304ddf), span * .61f)
                onDrawBehind {
                    val phase = AuroraDrift.phase(elapsed.longValue)
                    drawRect(Color(0xff050919))
                    light(teal, AuroraDrift.teal(phase))
                    light(violet, AuroraDrift.violet(phase))
                    light(blue, AuroraDrift.blue(phase))
                }
            }
        }
    })
}
