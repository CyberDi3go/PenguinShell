// SPDX-License-Identifier: GPL-3.0-or-later
package org.nivoshell.penguinshell.ui.settings

import android.content.res.Resources
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Shader
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable

/**
 * The six launcher actions are opaque circular buttons. The two directions
 * between home and the drawer share the accent, so returning is easy to spot.
 * Rasterize at display density once, including the edge and the inner glyph.
 */
internal fun mobileMarks(resources: Resources, accent: Int): Map<String, Drawable> {
    val size = (resources.displayMetrics.density * 72f).toInt().coerceIn(72, 256)
    val finish = IconFinish(96, shadedBase = true)
    fun draw(top: Int, bottom: Int, ink: Int, block: Canvas.(Paint) -> Unit): Drawable {
        val bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            strokeJoin = Paint.Join.ROUND
            strokeCap = Paint.Cap.ROUND
        }
        Canvas(bitmap).apply {
            scale(size / 96f, size / 96f)
            paint.shader = LinearGradient(24f, 4f, 72f, 92f, top, bottom, Shader.TileMode.CLAMP)
            drawCircle(48f, 48f, 48f, paint)
            finish.draw(this)
            paint.style = Paint.Style.STROKE
            paint.shader = null
            paint.color = ink
            paint.strokeWidth = 6.5f
            block(paint)
        }
        return BitmapDrawable(resources, bitmap).apply { this.paint.isFilterBitmap = true }
    }
    val tint = accent or Color.BLACK
    val highlight = Color.rgb(
        Color.red(tint) * 2 / 3 + 85, Color.green(tint) * 2 / 3 + 85, Color.blue(tint) * 2 / 3 + 85
    )
    val charcoal = 0xff10202b.toInt()
    return linkedMapOf(
        "terminal" to draw(0xff174644.toInt(), 0xff0a2328.toInt(), 0xff96ffda.toInt()) { ink ->
            drawPath(Path().apply {
                moveTo(24f, 30f)
                lineTo(42f, 48f)
                lineTo(24f, 66f)
                moveTo(49f, 66f)
                lineTo(72f, 66f)
            }, ink)
        },
        "debian" to draw(0xff67223e.toInt(), 0xff330f24.toInt(), 0xffff96b3.toInt()) { ink ->
            ink.style = Paint.Style.FILL
            drawPath(Path().apply {
                moveTo(54f, 79f)
                cubicTo(36f, 76f, 21f, 61f, 21f, 45f)
                cubicTo(20f, 27f, 35f, 15f, 51f, 17f)
                cubicTo(67f, 18f, 77f, 29f, 75f, 45f)
                cubicTo(74f, 56f, 66f, 63f, 55f, 63f)
                cubicTo(43f, 63f, 34f, 54f, 37f, 43f)
                cubicTo(39f, 35f, 47f, 32f, 54f, 36f)
                cubicTo(45f, 35f, 41f, 44f, 46f, 51f)
                cubicTo(51f, 57f, 60f, 56f, 64f, 48f)
                cubicTo(70f, 37f, 62f, 26f, 50f, 25f)
                cubicTo(37f, 24f, 28f, 35f, 30f, 49f)
                cubicTo(32f, 64f, 40f, 72f, 54f, 79f)
                close()
            }, ink)
        },
        "wrench" to draw(0xff394772.toInt(), 0xff202740.toInt(), 0xffd7e3ff.toInt()) { ink ->
            ink.style = Paint.Style.FILL
            drawPath(Path().apply {
                fillType = Path.FillType.EVEN_ODD
                moveTo(48f, 39f)
                cubicTo(45f, 27f, 58f, 17f, 68f, 23f)
                lineTo(57f, 34f)
                lineTo(59f, 40f)
                lineTo(65f, 42f)
                lineTo(76f, 31f)
                cubicTo(80f, 42f, 70f, 53f, 58f, 50f)
                lineTo(35f, 72f)
                cubicTo(27f, 80f, 16f, 69f, 24f, 61f)
                close()
                addCircle(30f, 66f, 3.5f, Path.Direction.CW)
            }, ink)
        },
        "drawer" to draw(highlight, tint, charcoal) { ink ->
            ink.style = Paint.Style.FILL
            for (x in -1..1) for (y in -1..1) {
                drawCircle(48f + x * 18f, 48f + y * 18f, 5.3f, ink)
            }
        },
        "back" to draw(highlight, tint, charcoal) { ink ->
            ink.strokeWidth = 5.8f
            drawPath(Path().apply {
                moveTo(22f, 45f)
                lineTo(45f, 24f)
                quadTo(48f, 21f, 51f, 24f)
                lineTo(74f, 45f)
                moveTo(28f, 41f)
                lineTo(28f, 66f)
                quadTo(28f, 71f, 33f, 71f)
                lineTo(63f, 71f)
                quadTo(68f, 71f, 68f, 66f)
                lineTo(68f, 41f)
                moveTo(48f, 70f)
                lineTo(48f, 55f)
            }, ink)
        },
        "find" to draw(0xffd9ebff.toInt(), 0xff82b6fc.toInt(), 0xff122841.toInt()) { ink ->
            drawCircle(43f, 43f, 19.5f, ink)
            drawLine(57f, 57f, 72f, 72f, ink)
            ink.strokeWidth = 3.4f
            drawArc(32f,32f,54f,54f,194f,57f,false,ink)
        }
    )
}
