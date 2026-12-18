// SPDX-License-Identifier: GPL-3.0-or-later
package org.nivoshell.penguinshell.ui.snap

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Shader
import android.graphics.drawable.BitmapDrawable
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.unit.dp
import app.cash.paparazzi.DeviceConfig
import app.cash.paparazzi.Paparazzi
import org.junit.Rule
import org.junit.Test
import org.nivoshell.penguinshell.ui.settings.MobileIconRenderer
import org.nivoshell.penguinshell.ui.settings.mobileMarks

/** Flat test artwork alongside the real launcher buttons, without querying installed packages. */
class IconFinishSnapshots {
    @get:Rule val paparazzi = Paparazzi(
        deviceConfig = DeviceConfig.PIXEL_5.copy(
            screenWidth = 984, screenHeight = 984, xdpi = 480, ydpi = 480,
            density = com.android.resources.Density.create(480)
        ),
        theme = "android:Theme.Material.NoActionBar", showSystemUi = false, useDeviceResolution = true
    )

    @Test fun circles() {
        val marks = mobileMarks(paparazzi.resources, 0xff83efd3.toInt())
        fun native(id: String) = (marks.getValue(id) as BitmapDrawable).bitmap
        val full = MobileIconRenderer(216, false)
        val simple = MobileIconRenderer(216, true)
        // The source is intentionally square and has no edge treatment.
        fun app(renderer: MobileIconRenderer, fill: Int, symbol: Canvas.(Paint) -> Unit): Bitmap {
            val bitmap = Bitmap.createBitmap(216, 216, Bitmap.Config.ARGB_8888)
            Canvas(bitmap).apply {
                scale(216 / 96f, 216 / 96f)
                drawColor(fill)
                symbol(Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = -1
                    style = Paint.Style.STROKE
                    strokeCap = Paint.Cap.ROUND
                    strokeJoin = Paint.Join.ROUND
                    strokeWidth = 5f
                })
            }
            return renderer.render(BitmapDrawable(paparazzi.resources, bitmap))
        }
        val audio = app(simple, 0xff18b767.toInt()) { p ->
            p.strokeWidth = 6f
            listOf(6f, 16f, 24f, 12f, 18f, 6f).forEachIndexed { i, h ->
                drawLine(23f + i * 10, 48f - h, 23f + i * 10, 48f + h, p)
            }
        }
        val orbit = app(full, 0xff000000.toInt()) { p ->
            rotate(-30f, 48f, 48f)
            p.strokeWidth = 4f
            drawArc(28f, 28f, 68f, 68f, 174f, 192f, false, p)
            drawArc(28f, 28f, 68f, 68f, 41f, 98f, false, p)
            drawArc(16f, 40f, 80f, 56f, -44f, 268f, false, p)
        }
        val sun = app(full, -1) { p ->
            p.color = 0xff0a1221.toInt()
            drawCircle(48f, 48f, 13f, p)
            repeat(8) {
                drawLine(48f, 21f, 48f, 26f, p)
                rotate(45f, 48f, 48f)
            }
        }
        val mail = app(simple, 0xff1666ff.toInt()) { p ->
            drawRoundRect(21f, 28f, 75f, 68f, 8f, 8f, p)
            drawLine(23f, 33f, 48f, 51f, p)
            drawLine(48f, 51f, 73f, 33f, p)
        }
        val folder = app(full, 0xffffb30a.toInt()) { p ->
            p.style = Paint.Style.FILL
            drawRoundRect(20f, 26f, 46f, 48f, 6f, 6f, p)
            drawRoundRect(20f, 33f, 76f, 70f, 6f, 6f, p)
        }
        val camera = app(simple, 0xffef4276.toInt()) { p ->
            drawPaint(Paint().apply {
                shader = LinearGradient(72f, 0f, 24f, 96f,
                    intArrayOf(0xff763dea.toInt(), 0xffed3486.toInt(), 0xffff973e.toInt()),
                    null, Shader.TileMode.CLAMP)
            })
            drawRoundRect(20f, 31f, 76f, 70f, 8f, 8f, p)
            drawCircle(48f, 50.5f, 10f, p)
            drawLine(38f, 22f, 58f, 22f, p)
        }
        val rows = listOf(
            listOf(native("terminal"), audio, orbit),
            listOf(sun, mail, native("wrench")),
            listOf(folder, native("debian"), camera, native("drawer"))
        )
        paparazzi.snapshot {
            Column(Modifier.fillMaxSize().drawBehind {
                drawRect(Brush.radialGradient(
                    listOf(Color(0xff326e68), Color(0xff1a4049), Color(0xff07141e)),
                    center = Offset(size.width * .76f, size.height * .30f), radius = size.width * .93f
                ))
            }, horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(24.dp, Alignment.CenterVertically)) {
                for (row in rows) {
                    Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                        val diameter = if (row.size == 3) 80.dp else 56.dp
                        for (icon in row) Image(icon.asImageBitmap(), null, Modifier.size(diameter))
                    }
                }
            }
        }
    }
}
