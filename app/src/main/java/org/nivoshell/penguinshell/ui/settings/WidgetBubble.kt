// SPDX-License-Identifier: GPL-3.0-or-later
package org.nivoshell.penguinshell.ui.settings

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.Shader
import android.graphics.Typeface
import androidx.compose.foundation.Canvas as ComposeCanvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties

/** Same circular artwork for cached launcher bitmaps and the provider control panel. */
private class WidgetGlass(private val d: Float, private val tint: Color, private val level: Float?) {
    private val radius = d * .5f
    private val glass = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        shader = RadialGradient(d * .29f, d * .14f, d,
            intArrayOf(lerp(Color(0xf21d2b40), tint, .22f).toArgb(), 0xe9101b2b.toInt(), 0xf40c1220.toInt()),
            null, Shader.TileMode.CLAMP)
    }
    private val rim = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = (d * .012f).coerceAtLeast(1f)
        shader = LinearGradient(0f, 0f, d, d,
            intArrayOf(0x88ffffff.toInt(), tint.copy(.17f).toArgb(), tint.copy(.36f).toArgb()),
            null, Shader.TileMode.CLAMP)
    }
    private val track = if (level != null) Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = (d * .028f).coerceAtLeast(1f)
        strokeCap = Paint.Cap.ROUND
    } else null

    fun draw(canvas: Canvas) {
        canvas.drawCircle(radius, radius, radius, glass)
        canvas.drawCircle(radius, radius, radius - rim.strokeWidth * .5f, rim)
        if (level != null && track != null) {
            val r = d * .441f
            track.color = tint.copy(.13f).toArgb()
            canvas.drawCircle(radius, radius, r, track)
            track.color = tint.toArgb()
            canvas.drawArc(radius - r, radius - r, radius + r, radius + r,
                -90f, 360f * level.coerceIn(0f, 1f), false, track)
        }
    }
}

internal fun drawWidgetGlass(canvas: Canvas, tint: Color, level: Float? = null) {
    WidgetGlass(minOf(canvas.width, canvas.height).toFloat(), tint, level).draw(canvas)
}

internal fun Modifier.widgetGlass(tint: Color, level: Float? = null): Modifier =
    clip(CircleShape).drawWithCache {
        val glass = WidgetGlass(size.minDimension.coerceAtLeast(1f), tint, level)
        onDrawBehind { drawIntoCanvas { glass.draw(it.nativeCanvas) } }
    }

internal fun WidgetItem.tint(accent: Color) = when (this) {
    WidgetItem.Cpu, WidgetItem.PhoneCpu -> Color(0xffc7baff)
    WidgetItem.Battery -> Color(0xffa6f2c2)
    WidgetItem.Temperature -> Color(0xffffc69f)
    WidgetItem.Previous, WidgetItem.Next -> Color(0xffb0bfff)
    else -> lerp(accent, Color.White, .24f)
}

/** Called only when the reading or appearance changes. The physics view draws the result as-is. */
internal fun renderWidgetBall(edge: Int, reading: WidgetReading, accent: Color): Bitmap {
    val bitmap = Bitmap.createBitmap(edge, edge, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bitmap)
    val ink = reading.item.tint(accent)
    drawWidgetGlass(canvas, ink, reading.level)
    if (reading.item.group == WidgetCard.Music) {
        val play = reading.item == WidgetItem.Play
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = if (play) ink.toArgb() else android.graphics.Color.WHITE
            strokeWidth = edge * .047f
            strokeCap = Paint.Cap.ROUND
        }
        canvas.translate(edge * .5f, edge * .5f)
        if (reading.item == WidgetItem.Previous) canvas.scale(-1f, 1f)
        val d = edge * .18f
        val left = if (play) -1.2f * d else -.85f * d
        canvas.drawPath(Path().apply {
            moveTo(left, -d)
            lineTo(left + 1.36f * d, 0f)
            lineTo(left, d)
            close()
        }, paint)
        repeat(if (play) 2 else 1) { bar ->
            val x = d * (if (play) .55f + bar * .52f else .96f)
            canvas.drawLine(x, -.83f * d, x, .83f * d, paint)
        }
    } else {
        drawReading(canvas, edge.toFloat(), reading, ink)
    }
    return bitmap
}

private fun drawReading(canvas: Canvas, d: Float, reading: WidgetReading, tint: Color) {
    val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.SUBPIXEL_TEXT_FLAG).apply {
        typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
        textAlign = Paint.Align.CENTER
    }
    fun line(text: String, color: Color, y: Float, height: Float, width: Float) {
        paint.color = color.toArgb()
        paint.textSize = d * height
        val extent = paint.measureText(text)
        if (extent > d * width) paint.textSize *= d * width / extent
        canvas.drawText(text, d * .5f, d * y - (paint.ascent() + paint.descent()) * .5f, paint)
    }
    if (reading.item == WidgetItem.Clock) {
        line(reading.value, Color.White, .418f, .27f, .82f)
        line(reading.caption, tint, .664f, .145f, .74f)
    } else if (reading.detail != null) {
        line(reading.caption, tint, .285f, .145f, .59f)
        line(reading.value, Color.White, .483f, .246f, .76f)
        line(reading.detail, Color(0xffd9e5f6), .688f, .128f, .65f)
    } else {
        line(reading.caption, tint, .35f, .153f, .69f)
        line(reading.value, Color.White, .579f, .246f, .77f)
    }
}

@Composable
internal fun WidgetDialog(
    tint: Color, onDismiss: () -> Unit, level: Float? = null, content: @Composable BoxScope.() -> Unit
) {
    Dialog(onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        org.nivoshell.penguinshell.LauncherDialogBars()
        BoxWithConstraints(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing).padding(8.dp),
            contentAlignment = Alignment.Center) {
            Spacer(Modifier.fillMaxSize().clearAndSetSemantics {}
                .clickable(interactionSource = null, indication = null, onClick = onDismiss))
            Box(Modifier.size(minOf(maxWidth, maxHeight, 560.dp)).widgetGlass(tint, level),
                contentAlignment = Alignment.Center, content = content)
            ComposeCanvas(Modifier.align(Alignment.TopEnd).size(48.dp).widgetGlass(tint)
                .semantics { contentDescription = "Cerrar widget" }
                .clickable(role = Role.Button, onClick = onDismiss)) {
                val d = 7.dp.toPx()
                for (sign in listOf(-1f, 1f)) {
                    val offset = Offset(d, sign * d)
                    drawLine(Color.White, center - offset, center + offset, 2.dp.toPx(), StrokeCap.Round)
                }
            }
        }
    }
}
