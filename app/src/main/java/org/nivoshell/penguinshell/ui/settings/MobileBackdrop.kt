// SPDX-License-Identifier: GPL-3.0-or-later
package org.nivoshell.penguinshell.ui.settings

import android.graphics.Bitmap
import android.os.Build
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.produceState
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.BlurEffect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.layout
import androidx.compose.ui.unit.Constraints
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.withContext
import org.nivoshell.penguinshell.ui.theme.TerminalTheme
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

internal object MobilePhoto {
    const val BLACK = 0
    const val LINKED = 1
    const val OWN = 2
    /** The wallpaper set in Android. The window lets it through, so no permission or copy is needed. */
    const val ANDROID = 5

    fun source(saved: Int, previouslyLinked: Boolean) = when (saved) {
        -1 -> if (previouslyLinked) LINKED else ANDROID
        LINKED, OWN, ANDROID -> saved
        else -> MobileScene.from(saved)?.source ?: BLACK
    }

    fun blur(value: Int) = value.coerceIn(0, 32)
    fun shade(value: Int) = value.coerceIn(0, 90)

    // One unit is 1/400 of the short side. The preview and the launcher show
    // the same relative softness regardless of density and orientation.
    fun radius(value: Int, width: Int, height: Int) = min(width, height) * blur(value) / 400f

    fun sample(width: Int, height: Int, limit: Int): Pair<Int, Int> {
        val scale = min(1f, limit.toFloat() / max(width, height))
        return max(1, (width * scale).roundToInt()) to max(1, (height * scale).roundToInt())
    }

    // Three separable box passes approximate a Gaussian for the opaque JPEG.
    // Replicate edge pixels so even a white photo has no dark rim. Sliding
    // sums keep the cost per output pixel independent of the chosen radius.
    fun soften(pixels: IntArray, width: Int, height: Int, radius: Int) {
        if (radius <= 0) return
        val scratch = IntArray(pixels.size)
        val count = 2 * radius + 1
        fun sweep(src: IntArray, dst: IntArray, lines: Int, length: Int, step: Int, stride: Int) {
            for (line in 0 until lines) {
                val start = line * stride
                var red = 0
                var green = 0
                var blue = 0
                for (offset in -radius..radius) {
                    val pixel = src[start + offset.coerceIn(0, length - 1) * step]
                    red += pixel ushr 16 and 255
                    green += pixel ushr 8 and 255
                    blue += pixel and 255
                }
                for (i in 0 until length) {
                    dst[start + i * step] = (255 shl 24) or
                        (((red + radius) / count) shl 16) or
                        (((green + radius) / count) shl 8) or ((blue + radius) / count)
                    val left = src[start + max(0, i - radius) * step]
                    val right = src[start + min(length - 1, i + radius + 1) * step]
                    red += (right ushr 16 and 255) - (left ushr 16 and 255)
                    green += (right ushr 8 and 255) - (left ushr 8 and 255)
                    blue += (right and 255) - (left and 255)
                }
            }
        }
        repeat(3) {
            sweep(pixels, scratch, height, width, 1, width)
            sweep(scratch, pixels, width, height, width, 1)
        }
    }
}

/** Draw just the wallpaper. Terminal effects and floating controls are separate layers. */
@Composable
internal fun MobileBackdrop(
    studio: Studio, theme: TerminalTheme, image: ImageBitmap? = null,
    blur: Int = studio.mobileBlur, shade: Int = studio.mobileShade,
    active: Boolean = false
) {
    val full = Modifier.fillMaxSize()
    when (studio.mobileSource) {
        MobilePhoto.LINKED -> Box(full.background(theme.background)) {
            StudioBackground(studio, theme, image, 0, false)
        }
        MobilePhoto.ANDROID -> if (shade > 0) Box(full.background(Color.Black.copy(alpha = MobilePhoto.shade(shade) / 100f)))
        MobilePhoto.OWN -> Box(full.background(Color.Black)) {
            key(studio, studio.mobileRevision) {
                val photo by produceState<ImageBitmap?>(null) { value = studio.readMobilePhoto() }
                photo?.let { PhotoLayer(it, MobilePhoto.blur(blur)) }
            }
            if (shade > 0) Box(full.background(Color.Black.copy(alpha = MobilePhoto.shade(shade) / 100f)))
        }
        else -> {
            val scene = MobileScene.from(studio.mobileSource)
            if (scene == null) Box(full.background(Color.Black))
            else MobileScenery(scene, active)
        }
    }
}

@Composable
private fun PhotoLayer(photo: ImageBitmap, blur: Int) {
    val full = Modifier.fillMaxSize()
    if (blur == 0) {
        Image(photo, null, full, contentScale = ContentScale.Crop)
    } else if (Build.VERSION.SDK_INT >= 31) {
        // Crop *before* filtering. Blur a bounded RenderNode, never a full
        // display-sized layer containing the launcher and its animated icons.
        val layer = full.layout { child, constraints ->
            val w = constraints.maxWidth
            val h = constraints.maxHeight
            val (sw, sh) = MobilePhoto.sample(w, h, if (blur < 5) 1024 else 640)
            val item = child.measure(Constraints.fixed(sw, sh))
            val radius = MobilePhoto.radius(blur, sw, sh).coerceAtLeast(.5f)
            val effect = BlurEffect(radius, radius, TileMode.Clamp)
            layout(w, h) {
                item.placeWithLayer(0, 0) {
                    transformOrigin = TransformOrigin(0f, 0f)
                    scaleX = w.toFloat() / sw
                    scaleY = h.toFloat() / sh
                    renderEffect = effect
                }
            }
        }
        Image(photo, null, layer, contentScale = ContentScale.Crop)
    } else {
        // API 29–30 have no RenderEffect. Sample once and keep only the latest
        // pending radius. A continuous drag never starves the worker or queues
        // up a sequence of outdated frames. At rest the flow does no work.
        val amount by rememberUpdatedState(blur)
        val softened by produceState<ImageBitmap?>(null, photo) {
            try {
                withContext(Dispatchers.Default) {
                    val (w, h) = MobilePhoto.sample(photo.width, photo.height, 512)
                    val original = photo.asAndroidBitmap()
                    val small = Bitmap.createScaledBitmap(original, w, h, true)
                    val source = IntArray(w * h)
                    try {
                        small.getPixels(source, 0, w, 0, 0, w, h)
                    } finally {
                        if (small !== original) small.recycle()
                    }
                    snapshotFlow { MobilePhoto.radius(amount, w, h).roundToInt().coerceAtLeast(1) }
                        .conflate().collect { radius ->
                            val pixels = source.copyOf()
                            MobilePhoto.soften(pixels, w, h, radius)
                            ensureActive()
                            value = Bitmap.createBitmap(pixels, w, h, Bitmap.Config.ARGB_8888).asImageBitmap()
                            delay(16)
                        }
                }
            } catch (_: OutOfMemoryError) {
                // Retain the previous frame or black. Never expose a sharp photo
                // when the user requested a blurred background.
            }
        }
        softened?.let { Image(it, null, full, contentScale = ContentScale.Crop) }
    }
}
