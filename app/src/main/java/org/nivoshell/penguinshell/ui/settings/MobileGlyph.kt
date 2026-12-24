// SPDX-License-Identifier: GPL-3.0-or-later
package org.nivoshell.penguinshell.ui.settings

import kotlin.math.abs
import kotlin.math.sqrt

/** Decide once, at rasterization time, whether a layer is suitable for a tinted circle. */
internal enum class MobileGlyph {
    Complete, Original, Silhouette;

    companion object {
        /**
         * Some launchers hand out a second, padded tile inside the adaptive
         * foreground. Measure its opaque inscribed circle before adding any
         * backing. Never enlarge a cutout, a wordmark or a single-color glyph.
         * Coordinates are doubled so odd and even textures share a pixel center.
         */
        fun plateScale(pixels: IntArray, edge: Int): Float {
            if (edge < 16) return 1f
            val size2 = edge * edge
            val center = pixels[edge / 2 * edge + edge / 2]
            var nearest = size2
            var extent = 0
            var contrast = 0
            val step = (edge / 80).coerceAtLeast(1)
            for (y in step / 2 until edge step step) {
                val dy = abs(2 * y + 1 - edge)
                for (x in step / 2 until edge step step) {
                    val dx = abs(2 * x + 1 - edge)
                    val distance = dx * dx + dy * dy
                    val c = pixels[y * edge + x]
                    if (c ushr 24 < 230) {
                        // A safe central area must be completely filled.
                        if (distance * 100 < size2 * 36) return 1f
                        nearest = minOf(nearest, distance)
                    } else {
                        extent = maxOf(extent, dx, dy)
                        if (distance * 100 < size2 * 36 &&
                            (abs((c and 255) - (center and 255)) > 48 ||
                                abs((c shr 8 and 255) - (center shr 8 and 255)) > 48 ||
                                abs((c shr 16 and 255) - (center shr 16 and 255)) > 48)
                        ) contrast++
                    }
                }
            }
            // A centered square, squircle or circle has equal axial radii.
            if (nearest == size2 || extent * extent > nearest * 1.22f ||
                contrast * step * step * 200 < size2) return 1f
            val diameter = sqrt(nearest.toFloat()) - 2 * step
            return (edge / diameter).coerceIn(1f, 1.75f)
        }

        fun classify(pixels: IntArray, edge: Int, monochrome: Boolean): MobileGlyph {
            if (edge < 8) return Complete
            var total = 0
            var ink = 0
            var dark = 0
            var white = 0
            var clipped = 0
            val step = (edge / 32).coerceAtLeast(1)
            for (y in step / 2 until edge step step) {
                for (x in step / 2 until edge step step) {
                    total++
                    val c = pixels[y * edge + x]
                    if (c ushr 24 < 128) continue
                    ink++
                    val dx = 2 * x + 1 - edge
                    val dy = 2 * y + 1 - edge
                    if (dx * dx + dy * dy > edge * edge) clipped++
                    val r = (c ushr 16) and 255
                    val g = (c ushr 8) and 255
                    val b = c and 255
                    if (minOf(r, g, b) > 226) white++
                    if (r * 3 + g * 6 + b < 560) dark++
                }
            }
            // Some adaptive foregrounds are opaque plates, shadows or tiny details.
            // Keep the entire artwork when the layer cannot identify the app alone.
            if (ink * 100 < total * 4 || ink * 100 > total * 62 || clipped * 50 > ink)
                return Complete
            if (monochrome || white * 100 >= ink * 97) return Silhouette
            if (dark * 4 > ink) return Complete
            return Original
        }

        /** A representative hue without transparent RGB padding or a large temporary palette. */
        fun artColor(pixels: IntArray, edge: Int): Int {
            val step = (edge / 24).coerceAtLeast(1)
            var count = 0
            var red = 0
            var green = 0
            var blue = 0
            for (y in step / 2 until edge step step) {
                for (x in step / 2 until edge step step) {
                    val pixel = pixels[y * edge + x]
                    if (pixel ushr 24 < 128) continue
                    red += (pixel ushr 16) and 255
                    green += (pixel ushr 8) and 255
                    blue += pixel and 255
                    count++
                }
            }
            if (count == 0) return 0xffa4bddf.toInt()
            return (255 shl 24) or (red / count shl 16) or (green / count shl 8) or (blue / count)
        }

        // Linear-light conversion is tabulated once. A blue or purple logo
        // needs a different contrast decision than an equally bright green one.
        private val linear = DoubleArray(256) {
            val c = it / 255.0
            if (c <= .04045) c / 12.92 else Math.pow((c + .055) / 1.055, 2.4)
        }

        /** Each symbol gets an opaque light or dark version of its hue. */
        /** Backing for loose artwork that keeps its own colors: light, and never black. */
        fun plate(art: Int): Int {
            val light = minOf(art ushr 16 and 255, art ushr 8 and 255, art and 255)
            return if (light > 205) 0xff66758c.toInt() else 0xfff2f4f7.toInt()
        }

        fun disc(art: Int): Int {
            val r = (art ushr 16) and 255
            val g = (art ushr 8) and 255
            val b = art and 255
            val luminance = linear[r] * .2126 + linear[g] * .7152 + linear[b] * .0722
            val base = if (luminance >= .18) 0xff101720.toInt() else 0xffdce1e5.toInt()
            return base + ((r / 10) shl 16) + ((g / 10) shl 8) + b / 10
        }

        /**
         * Loose artwork, such as a white line symbol, must fit inside the circle.
         * A tile that already fills it stays at full size and loses only its corners.
         */
        fun containScale(pixels: IntArray, edge: Int): Float {
            val size2 = edge * edge
            var inside = 0
            var filled = 0
            var reach = 0
            for (y in 0 until edge) {
                val dy = abs(2 * y + 1 - edge)
                for (x in 0 until edge) {
                    val dx = abs(2 * x + 1 - edge)
                    val distance = dx * dx + dy * dy
                    val ink = pixels[y * edge + x] ushr 24 > 40
                    if (distance <= size2) {
                        inside++
                        if (ink) filled++
                    }
                    if (ink && distance > reach) reach = distance
                }
            }
            if (inside == 0 || filled * 100 >= inside * 90) return 1f
            // Leave the same breathing room as our own simplified symbols.
            return (edge * .86f / sqrt(reach.toFloat().coerceAtLeast(1f))).coerceIn(.5f, 1f)
        }

        /** The dark end of the one-color ramp, also used behind transparent artwork. */
        fun shadow(tint: Int): Int = ramp(tint, 0f)

        private fun ramp(tint: Int, level: Float): Int {
            val amount = .15f + .85f * level.coerceIn(0f, 1f)
            fun channel(shift: Int) = ((tint ushr shift and 255) * amount + .5f).toInt()
            return (255 shl 24) or (channel(16) shl 16) or (channel(8) shl 8) or channel(0)
        }

        /**
         * Map brightness to shades of one color. The rim decides which end is the
         * background, so white and black tiles both become a dark disc with a light symbol.
         */
        fun duotone(pixels: IntArray, edge: Int, tint: Int) {
            fun light(c: Int) = ((c ushr 16 and 255) * 54 + (c ushr 8 and 255) * 183 + (c and 255) * 19) / 65280f
            var low = 1f
            var high = 0f
            var rim = 0f
            var ring = 0
            val size2 = edge * edge
            for (y in 0 until edge) {
                val dy = 2 * y + 1 - edge
                for (x in 0 until edge) {
                    val c = pixels[y * edge + x]
                    if (c ushr 24 < 128) continue
                    val dx = 2 * x + 1 - edge
                    val distance = dx * dx + dy * dy
                    if (distance > size2) continue
                    val value = light(c)
                    low = minOf(low, value)
                    high = maxOf(high, value)
                    if (distance * 100 > size2 * 72) {
                        rim += value
                        ring++
                    }
                }
            }
            val range = high - low
            // Artwork with a transparent rim sits on our own dark disc.
            val loose = ring * 100 < size2 * 10
            val invert = !loose && range > 0f && (rim / ring - low) / range > .5f
            for (i in pixels.indices) {
                val c = pixels[i]
                val alpha = c ushr 24
                if (alpha == 0) continue
                val level = if (range < .06f) (if (loose) 1f else .35f) else {
                    val place = ((light(c) - low) / range).coerceIn(0f, 1f)
                    val shade = if (invert) 1f - place else place
                    if (loose) .45f + .55f * shade else shade
                }
                pixels[i] = (alpha shl 24) or (ramp(tint, level) and 0xffffff)
            }
        }

        /** Keep a recognizable brand hue on white glyphs, lifting dark colors for OLED. */
        fun tint(background: Int?): Int {
            val neutral = 0xfff2f6ff.toInt()
            if (background == null || background ushr 24 < 200) return neutral
            val r = (background ushr 16) and 255
            val g = (background ushr 8) and 255
            val b = background and 255
            if (maxOf(r, g, b) - minOf(r, g, b) < 38) return neutral
            val lift = ((1350 - (3 * r + 6 * g + b)) / 10).coerceAtLeast(0)
            fun boost(channel: Int) = (channel + lift).coerceAtMost(255)
            return (255 shl 24) or (boost(r) shl 16) or (boost(g) shl 8) or boost(b)
        }
    }
}
