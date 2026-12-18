// SPDX-License-Identifier: GPL-3.0-or-later
package org.nivoshell.penguinshell.ui.terminal

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Build
import android.os.PowerManager
import android.os.SystemClock
import androidx.compose.foundation.layout.Spacer
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import kotlinx.coroutines.delay
import org.nivoshell.penguinshell.ui.LocalAnimationsEnabled
import org.nivoshell.penguinshell.ui.theme.TerminalTheme
import kotlin.math.roundToInt

@Immutable
internal data class CrtStyle(val strength: Int, val speed: Int)

/** No polling. Observe power changes only while a CRT surface is visible. */
@Composable
internal fun powerSaver(): Boolean {
    val context = LocalContext.current.applicationContext
    val power = remember(context) { context.getSystemService(PowerManager::class.java) }
    var saving by remember(power) { mutableStateOf(power?.isPowerSaveMode == true) }
    DisposableEffect(context, power) {
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context, intent: Intent) {
                saving = power?.isPowerSaveMode == true
            }
        }
        val filter = IntentFilter(PowerManager.ACTION_POWER_SAVE_MODE_CHANGED)
        val registered = runCatching {
            if (Build.VERSION.SDK_INT >= 33) {
                context.registerReceiver(receiver, filter, Context.RECEIVER_NOT_EXPORTED)
            } else {
                @Suppress("UnspecifiedRegisterReceiverFlag")
                context.registerReceiver(receiver, filter)
            }
        }.isSuccess
        saving = !registered || power?.isPowerSaveMode == true
        onDispose { if (registered) context.unregisterReceiver(receiver) }
    }
    return saving
}

/**
 * This transparent layer has no input handlers. The repeating phosphor pattern
 * covers history, prompt and empty space in one pass. Only the overlay reads
 * the animation clock, so a frame never remeasures text or scrolls the list.
 */
@Composable
internal fun CrtOverlay(
    theme: TerminalTheme,
    modifier: Modifier,
    style: CrtStyle,
    preview: Boolean = false,
) {
    val sweep = remember(style) { CrtSweep(style.strength, style.speed) }
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val state by lifecycle.currentStateFlow.collectAsState()
    val focused = LocalWindowInfo.current.isWindowFocused
    val animations = LocalAnimationsEnabled.current
    val resumed = state == Lifecycle.State.RESUMED
    val saving = if (animations && resumed && focused) powerSaver() else false
    val move = CrtSweep.canMove(animations, resumed, focused, saving)
    val elapsed = remember(sweep) { mutableLongStateOf(0) }
    if (move) LaunchedEffect(sweep, preview) {
        val start = SystemClock.uptimeMillis() - elapsed.longValue
        while (!preview || elapsed.longValue < sweep.period) {
            delay(CrtSweep.FRAME_MS)
            elapsed.longValue = SystemClock.uptimeMillis() - start
        }
        if (preview) elapsed.longValue = sweep.period
    }

    Spacer(modifier.graphicsLayer().drawWithCache {
        val tint = if (theme.background.luminance() > .5f) Color.Black else theme.prompt
        val pitch = 2.6.dp.toPx().roundToInt().coerceAtLeast(4).toFloat()
        val clear = tint.copy(alpha = 0f)
        val shadow = Color.Black.copy(alpha = sweep.shadowAlpha)
        val stripes = Brush.verticalGradient(
            0f to clear, .17f to tint.copy(alpha = sweep.lineAlpha),
            .40f to clear, .68f to shadow, 1f to clear,
            startY = 0f, endY = pitch, tileMode = TileMode.Repeated,
        )
        val sheet = Size(size.width, size.height + pitch)
        val band = Size(size.width, (size.height * .18f).coerceIn(28.dp.toPx(), 128.dp.toPx()))
        val glow = Brush.verticalGradient(
            0f to clear, .53f to tint.copy(alpha = sweep.glowAlpha * .36f),
            .8f to tint.copy(alpha = sweep.glowAlpha), 1f to clear,
            startY = 0f, endY = band.height,
        )
        onDrawBehind {
            val phase = sweep.phase(elapsed.longValue)
            clipRect {
                translate(top = sweep.lineOffset(phase, pitch)) {
                    drawRect(stripes, size = sheet)
                }
                if (move) translate(top = sweep.beamOffset(phase, size.height, band.height)) {
                    drawRect(glow, size = band)
                }
            }
        }
    })
}
