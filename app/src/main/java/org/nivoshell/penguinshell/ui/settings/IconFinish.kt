// SPDX-License-Identifier: GPL-3.0-or-later
package org.nivoshell.penguinshell.ui.settings

import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.Shader

/**
 * One light source and one inset rim for launcher actions and third-party apps.
 * Reuse the shaders across the batch. All lighting is baked into the final bitmap,
 * before adding a work badge and without expanding the icon's collision bounds.
 */
internal class IconFinish(edge: Int, shadedBase: Boolean = false) {
    private val unit = edge / 96f
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    // Native controls already have a diagonal base gradient. Give a flat tile
    // the same depth, leaving a clear zone around the centre of its symbol.
    private val shade = if (shadedBase) null else LinearGradient(
        24f, 4f, 72f, 92f,
        intArrayOf(0x1affffff, 0x00ffffff, 0x00091020, 0x47091020),
        floatArrayOf(0f, .34f, .64f, 1f), Shader.TileMode.CLAMP
    )
    private val reflection = RadialGradient(
        29f, 9f, 71f, intArrayOf(0x30ffffff, 0x00ffffff, 0x00ffffff),
        floatArrayOf(0f, .60f, 1f), Shader.TileMode.CLAMP
    )
    private val bevel = RadialGradient(
        48f, 46f, 50f, intArrayOf(0x00142031, 0x00142031, 0x31142031),
        floatArrayOf(0f, .74f, 1f), Shader.TileMode.CLAMP
    )
    private val rim = LinearGradient(
        30f, 0f, 68f, 94f, 0x85ffffff.toInt(), 0x1affffff, Shader.TileMode.CLAMP
    )

    fun draw(canvas: Canvas) {
        val checkpoint = canvas.save()
        canvas.scale(unit, unit)
        paint.style = Paint.Style.FILL
        if (shade != null) {
            paint.shader = shade
            canvas.drawCircle(48f, 48f, 47.8f, paint)
        }
        paint.shader = reflection
        canvas.drawCircle(48f, 48f, 47.6f, paint)
        paint.shader = bevel
        canvas.drawCircle(48f, 48f, 47.7f, paint)
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = 1.45f
        paint.shader = rim
        canvas.drawCircle(48f, 48f, 47f, paint)
        canvas.restoreToCount(checkpoint)
    }
}
