// SPDX-License-Identifier: GPL-3.0-or-later
package org.nivoshell.penguinshell.ui.settings

import android.appwidget.AppWidgetHost
import android.appwidget.AppWidgetHostView
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProviderInfo
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.drawable.BitmapDrawable
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.View
import android.widget.RemoteViews
import android.widget.TextView
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import kotlin.math.roundToInt

// The home screen only renders previews. A provider can receive input in its
// separate control panel, opened explicitly from the widget settings.
private class ProviderHost(context: Context) : AppWidgetHost(context, HOST_ID) {
    override fun onCreateView(context: Context, id: Int, info: AppWidgetProviderInfo) =
        ProviderView(context)
}

private class ProviderView(context: Context) : AppWidgetHostView(context) {
    var onContent: (() -> Unit)? = null

    override fun updateAppWidget(remoteViews: RemoteViews?) {
        super.updateAppWidget(remoteViews)
        onContent?.invoke()
    }
}

private data class ProviderSize(val width: Int, val height: Int) {
    fun scale(edge: Int): Float {
        val (w, h) = providerFrame(edge, width, height)
        return minOf(w.toFloat() / width, h.toFloat() / height, 2f)
    }
}

@Suppress("DEPRECATION")
private fun ProviderHost.open(context: Context, id: Int, info: AppWidgetProviderInfo, size: ProviderSize) =
    runCatching {
        (createView(context, id, info) as ProviderView).apply {
            val density = resources.displayMetrics.density
            val w = (size.width / density).roundToInt()
            val h = (size.height / density).roundToInt()
            // Never resize a provider to the size of the moving disc.
            runCatching { updateAppWidgetSize(null, w, h, w, h) }
        }
    }.getOrNull()

private fun providerImage(
    context: Context, edge: Int, tint: Color, view: ProviderView? = null, size: ProviderSize? = null
): BitmapDrawable {
    val bitmap = Bitmap.createBitmap(edge, edge, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bitmap)
    drawWidgetGlass(canvas, tint)
    if (view == null || size == null) {
        val ink = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = tint.toArgb() }
        for (i in -1..1) canvas.drawCircle(edge * (.5f + i * .15f), edge * .5f, edge * .043f, ink)
    } else {
        val w = size.width
        val h = size.height
        val scale = size.scale(edge)
        view.measure(View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY))
        view.layout(0, 0, w, h)
        canvas.translate((edge - w * scale) / 2f, (edge - h * scale) / 2f)
        canvas.scale(scale, scale)
        canvas.clipRect(0, 0, w, h)
        view.draw(canvas)
    }
    return BitmapDrawable(context.resources, bitmap).apply { paint.isFilterBitmap = true }
}

@Composable
internal fun rememberProviderBalls(
    ids: List<Int>, accent: Color, live: Boolean, edge: Int
): List<WidgetBall> {
    if (ids.isEmpty()) return emptyList()
    val context = LocalContext.current
    val density = LocalDensity.current
    val host = remember(context, ids, live) {
        if (live) runCatching { ProviderHost(context) }.getOrNull() else null
    }
    DisposableEffect(host) {
        val started = host != null && runCatching { host.startListening() }.isSuccess
        onDispose { if (started) runCatching { host.stopListening() } }
    }
    val placeholder = remember(context, edge, accent) { providerImage(context, edge, accent) }
    return ids.map { id ->
        key(id) {
            val info = remember(host) {
                if (host == null) null else runCatching {
                    AppWidgetManager.getInstance(context).getAppWidgetInfo(id)
                }.getOrNull()
            }
            val label = remember(info) {
                runCatching { info?.loadLabel(context.packageManager) }.getOrNull() ?: "Widget"
            }
            val size = remember(info, density) { info?.let { providerSize(it, density) } }
            var image by remember(placeholder) { mutableStateOf(placeholder) }
            if (host != null && info != null && size != null) {
                DisposableEffect(host, size, placeholder) {
                    val view = host.open(context, id, info, size)
                    val main = Handler(Looper.getMainLooper())
                    var nextFrame = 0L
                    val render = Runnable {
                        nextFrame = SystemClock.uptimeMillis() + 2_000L
                        if (view != null) {
                            image = runCatching { providerImage(context, edge, accent, view, size) }
                                .getOrDefault(placeholder)
                        }
                    }
                    // Merge bursts into a single trailing update. The view stays
                    // detached from the launcher and has no frame callback.
                    view?.onContent = {
                        main.removeCallbacks(render)
                        main.postAtTime(render, nextFrame)
                    }
                    view?.onContent?.invoke()
                    onDispose {
                        view?.onContent = null
                        main.removeCallbacks(render)
                    }
                }
            }
            val available = info != null
            val art = if (!available && live) placeholder else image
            remember(art, label, available) {
                WidgetBall("@widget/provider/$id", art, if (available) label else "Widget no disponible")
            }
        }
    }
}

private fun providerSize(info: AppWidgetProviderInfo, density: androidx.compose.ui.unit.Density) =
    with(density) {
        ProviderSize(info.minWidth.coerceIn(80.dp.roundToPx(), 560.dp.roundToPx()),
            info.minHeight.coerceIn(64.dp.roundToPx(), 420.dp.roundToPx()))
    }

@Composable
internal fun ProviderControls(id: Int, info: AppWidgetProviderInfo, dismiss: () -> Unit) {
    val context = LocalContext.current
    val host = remember(context, id) { ProviderHost(context) }
    val size = providerSize(info, LocalDensity.current)
    DisposableEffect(host) {
        val started = runCatching { host.startListening() }.isSuccess
        onDispose { if (started) runCatching { host.stopListening() } }
    }
    WidgetDialog(tint = LocalTint.current, onDismiss = dismiss) {
        ExpandedProvider(host, id, info, size)
    }
}

@Composable
private fun ExpandedProvider(host: ProviderHost, id: Int, info: AppWidgetProviderInfo, size: ProviderSize) {
    AndroidView(factory = { owner ->
        host.open(owner, id, info, size) ?: TextView(owner).apply {
            text = "Widget no disponible"
            gravity = android.view.Gravity.CENTER
            setTextColor(android.graphics.Color.WHITE)
        }
    }, modifier = Modifier.fillMaxSize().layout { child, bounds ->
        val scale = size.scale(minOf(bounds.maxWidth, bounds.maxHeight))
        val view = child.measure(Constraints.fixed(size.width, size.height))
        layout(bounds.maxWidth, bounds.maxHeight) {
            view.placeWithLayer(((bounds.maxWidth - size.width * scale) / 2).roundToInt(),
                ((bounds.maxHeight - size.height * scale) / 2).roundToInt()) {
                transformOrigin = TransformOrigin(0f, 0f)
                scaleX = scale
                scaleY = scale
            }
        }
    })
}
