// SPDX-License-Identifier: GPL-3.0-or-later
package org.nivoshell.penguinshell.ui.settings

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.drawable.BitmapDrawable
import android.media.AudioManager
import android.os.BatteryManager
import android.os.SystemClock
import android.text.format.DateFormat
import android.view.KeyEvent
import androidx.compose.runtime.*
import kotlinx.coroutines.flow.StateFlow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.core.content.ContextCompat
import java.util.Date
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import org.nivoshell.penguinshell.ui.overlay.PerformanceReader

internal data class WidgetBall(
    val id: String,
    val icon: BitmapDrawable,
    val label: String,
    val onTap: (() -> Unit)? = null,
)

/** Supply real launcher bodies. Updating a reading only replaces that body's artwork and label. */
@Composable
internal fun rememberWidgetBalls(
    accent: Color, live: Boolean, economy: Boolean, iconDp: Int,
    monitor: StateFlow<PerformanceReader.Sample?>?
): List<WidgetBall> {
    val selection = widgetSelection()
    if (selection.empty) return emptyList()
    val context = LocalContext.current.applicationContext
    val items = remember(selection.cards) { selection.items }
    val clock = if (WidgetCard.Clock in selection.cards) rememberClock(live) else null
    val phone = WidgetCard.Phone in selection.cards
    val launcher = WidgetCard.Launcher in selection.cards
    val resources = if (phone || launcher) rememberResources(live, economy, phone, launcher, monitor) else null
    val battery = if (WidgetCard.Power in selection.cards) rememberBattery(live) else null
    val balls = ArrayList<WidgetBall>(items.size + selection.ids.size)
    val edge = widgetPixels(iconDp, LocalDensity.current.density)
    for (item in items) key(item) {
        val reading = when (item) {
            WidgetItem.Clock -> checkNotNull(clock)
            WidgetItem.Ram, WidgetItem.PhoneCpu, WidgetItem.Cpu, WidgetItem.LauncherRam ->
                WidgetValues.resource(item, resources)
            WidgetItem.Battery -> WidgetReading(item, battery?.charge?.let { "$it %" } ?: "—",
                caption = if (battery?.charging == true) "Cargando" else "Batería",
                level = battery?.charge?.div(100f))
            WidgetItem.Temperature -> WidgetReading(item, battery?.temperature ?: "—")
            else -> WidgetReading(item)
        }
        val icon = rememberWidgetIcon(context, edge, accent, reading, live)
        val label = reading.label
        balls.add(remember(icon, label, context) {
            val tap: (() -> Unit)? = if (item.group == WidgetCard.Music) {
                { dispatchMusic(context, item) }
            } else null
            WidgetBall(item.id, icon, label, tap)
        })
    }
    if (selection.ids.isNotEmpty()) balls.addAll(rememberProviderBalls(selection.ids, accent, live, edge))
    return balls
}

// The physical diameter never exceeds the preference. Keep small type legible at low densities.
internal fun widgetPixels(iconDp: Int, density: Float) = (iconDp * density).roundToInt().coerceIn(96, 288)

private class RenderedWidget(val reading: WidgetReading, val icon: BitmapDrawable)

@Composable
private fun rememberWidgetIcon(
    context: Context, edge: Int, accent: Color, reading: WidgetReading, visible: Boolean
): BitmapDrawable {
    fun render() = RenderedWidget(reading, BitmapDrawable(context.resources,
        renderWidgetBall(edge, reading, accent)).apply { paint.isFilterBitmap = true })
    // Publish a complete set immediately. Repaint only dirty, visible widgets,
    // away from the physics/render loop. Never mutate a bitmap held by the view.
    var rendered by remember(context, edge, accent, reading.item) { mutableStateOf(render()) }
    LaunchedEffect(visible, reading, edge, accent) {
        if (visible && rendered.reading != reading) rendered = withContext(Dispatchers.Default) { render() }
    }
    return rendered.icon
}

@Composable
internal fun rememberClock(active: Boolean): WidgetReading {
    val context = LocalContext.current
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(active) {
        while (active) {
            now = System.currentTimeMillis()
            delay(60_000 - now.mod(60_000L))
        }
    }
    return remember(context, LocalConfiguration.current.locales, now) {
        WidgetReading(WidgetItem.Clock, DateFormat.getTimeFormat(context).format(Date(now)),
            DateFormat.format("EEE d MMM", now).toString())
    }
}

@Composable
private fun rememberResources(
    active: Boolean, economy: Boolean, phone: Boolean, launcher: Boolean,
    monitor: StateFlow<PerformanceReader.Sample?>?
): PerformanceReader.Sample? {
    val context = LocalContext.current.applicationContext
    var sample by remember(monitor, phone, launcher) { mutableStateOf<PerformanceReader.Sample?>(null) }
    LaunchedEffect(context, active, economy, phone, launcher, monitor) {
        if (!active) return@LaunchedEffect
        val period = if (economy) 12_000L else 4_000L
        if (monitor != null) {
            // Share the panel's IO, without drawing four bitmaps on each graph update.
            var next = 0L
            monitor.collect { reading ->
                val now = SystemClock.elapsedRealtime()
                if (reading == null || now >= next) {
                    sample = reading
                    next = if (reading == null || reading.cpuPercent == null) 0L else now + period
                }
            }
        } else {
            val reader = PerformanceReader(context)
            var first = true
            while (true) {
                val reading = withContext(Dispatchers.IO) { reader.sample(phone, launcher) }
                sample = reading
                val warmup = first && (launcher || !reading.deviceCpuUnavailable)
                first = false
                delay(if (warmup) (if (economy) 3_000L else 1_500L) else period)
            }
        }
    }
    return sample
}

private data class WidgetBattery(
    val charge: Int? = null, val charging: Boolean = false, val temperature: String? = null
)

@Composable
private fun rememberBattery(active: Boolean): WidgetBattery {
    val context = LocalContext.current.applicationContext
    var battery by remember { mutableStateOf(WidgetBattery()) }
    DisposableEffect(context, active) {
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context, intent: Intent) {
                if (intent.action != Intent.ACTION_BATTERY_CHANGED) return
                battery = WidgetBattery(
                    WidgetValues.battery(intent.getIntExtra(BatteryManager.EXTRA_LEVEL, -1),
                        intent.getIntExtra(BatteryManager.EXTRA_SCALE, -1)),
                    intent.getIntExtra(BatteryManager.EXTRA_STATUS, -1) == BatteryManager.BATTERY_STATUS_CHARGING,
                    WidgetValues.temperature(intent.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, Int.MIN_VALUE))
                )
            }
        }
        val registered = active && runCatching {
            ContextCompat.registerReceiver(context, receiver, IntentFilter(Intent.ACTION_BATTERY_CHANGED),
                ContextCompat.RECEIVER_NOT_EXPORTED)
        }.isSuccess
        onDispose { if (registered) runCatching { context.unregisterReceiver(receiver) } }
    }
    return battery
}

private fun dispatchMusic(context: Context, item: WidgetItem) {
    val code = when (item) {
        WidgetItem.Previous -> KeyEvent.KEYCODE_MEDIA_PREVIOUS
        WidgetItem.Play -> KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE
        WidgetItem.Next -> KeyEvent.KEYCODE_MEDIA_NEXT
        else -> return
    }
    runCatching {
        val audio = context.getSystemService(AudioManager::class.java) ?: return
        audio.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, code))
        audio.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_UP, code))
    }
}
