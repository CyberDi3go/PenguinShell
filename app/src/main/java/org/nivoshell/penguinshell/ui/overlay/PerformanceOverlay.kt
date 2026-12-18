// SPDX-License-Identifier: GPL-3.0-or-later
package org.nivoshell.penguinshell.ui.overlay

import android.os.PowerManager
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.AbsoluteAlignment
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.*
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.withContext
import org.nivoshell.penguinshell.ui.LocalAnimationsEnabled
import kotlin.math.roundToInt

private val sea = Color(0xff84F0D8)
private val snow = Color(0xffF5F9FF)
private val iris = Color(0xffC6C1FF)
private const val POINTS = 24

/** A sibling of the three surfaces, never a system window or foreground service. */
@Composable
internal fun PerformanceOverlay(readings: MutableStateFlow<PerformanceReader.Sample?>) {
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val context = LocalContext.current.applicationContext
    val sample by readings.collectAsState()
    var history by remember { mutableStateOf(emptyList<Float>()) }
    var expanded by rememberSaveable { mutableStateOf(true) }
    LaunchedEffect(lifecycle, context, readings) {
        val power = context.getSystemService(PowerManager::class.java)
        lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            val reader = PerformanceReader(context)
            history = emptyList()
            readings.value = null
            while (true) {
                val (reading, saving) = withContext(Dispatchers.IO) {
                    reader.sample() to (power?.isPowerSaveMode == true)
                }
                readings.value = reading
                reading.cpuPercent?.let { history = history.takeLast(POINTS - 1) + it }
                delay(monitorPeriod(expanded, saving))
            }
        }
    }
    var right by rememberSaveable { mutableStateOf(false) }
    var fraction by rememberSaveable { mutableFloatStateOf(.23f) }
    val dock = MonitorDock(right, fraction)
    BoxWithConstraints(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing).padding(6.dp),
        contentAlignment = AbsoluteAlignment.TopLeft) {
        val font = LocalDensity.current.fontScale.coerceAtLeast(1f)
        val roomy = maxHeight.value >= 184f * font && maxWidth.value >= 172f * font
        var size by remember { mutableStateOf(IntSize.Zero) }
        val dx = (constraints.maxWidth - size.width).coerceAtLeast(0)
        val dy = (constraints.maxHeight - size.height).coerceAtLeast(0)
        var drag by remember { mutableStateOf<Offset?>(null) }
        val move = LocalAnimationsEnabled.current
        val travel by rememberUpdatedState(IntSize(dx, dy))
        val held = drag
        // Animate a fraction rather than a pixel coordinate, so rotation and IME changes
        // cannot leave the chip stranded outside the current bounds.
        val movingX by animateFloatAsState(
            if (dx > 0 && held != null) held.x / dx else if (right) 1f else 0f,
            if (move && drag == null) tween(205) else snap(), label = "borde del monitor"
        )
        val movingY by animateFloatAsState(
            if (dy > 0 && held != null) held.y / dy else fraction,
            if (move && drag == null) tween(205) else snap(), label = "altura del monitor"
        )
        fun place(newDock: MonitorDock) {
            right = newDock.right
            fraction = newDock.heightFraction
        }
        val showDetails = expanded && roomy
        // A narrow split screen can be smaller than the compact readout at 200%
        // type. Shrink only the monitor text, only if the digits would be clipped.
        val density = LocalDensity.current
        val scale = if (showDetails) density.fontScale else minOf(
            density.fontScale, maxWidth.value / 158f, maxHeight.value / 68f
        ).coerceAtLeast(.65f)
        val fitted = remember(density, scale) { Density(density.density, scale) }
        CompositionLocalProvider(LocalDensity provides fitted) {
            MeterFace(sample, history, showDetails, Modifier
                .onSizeChanged { size = it }
                .layout { child, bounds ->
                    val chip = child.measure(bounds)
                    val spaceX = (bounds.maxWidth - chip.width).coerceAtLeast(0)
                    val spaceY = (bounds.maxHeight - chip.height).coerceAtLeast(0)
                    // Measure and place in the same frame, including while folding in a corner.
                    layout(chip.width, chip.height) {
                        chip.placeWithLayer(
                            (drag?.x ?: (movingX * spaceX)).roundToInt().coerceIn(0, spaceX),
                            (drag?.y ?: (movingY * spaceY)).roundToInt().coerceIn(0, spaceY)
                        )
                    }
                }
                .pointerInput(dock) {
                    try {
                        detectDragGestures(
                            onDragStart = { drag = Offset(movingX * travel.width, movingY * travel.height) },
                            onDragCancel = { drag = null },
                            onDragEnd = {
                                drag?.let { place(dock.drop(it.x, it.y, travel.width, travel.height)) }
                                drag = null
                            }
                        ) { change, delta ->
                            change.consume()
                            val pos = (drag ?: Offset.Zero) + delta
                            drag = Offset(pos.x.coerceIn(0f, travel.width.toFloat()), pos.y.coerceIn(0f, travel.height.toFloat()))
                        }
                    } finally { drag = null }
                }
                .semantics(mergeDescendants = true) {
                    customActions = listOf(
                        CustomAccessibilityAction(if(right) "Mover a la izquierda" else "Mover a la derecha") {
                            right = !right; true
                        },
                        CustomAccessibilityAction("Mover arriba") { fraction = .08f; true },
                        CustomAccessibilityAction("Mover abajo") { fraction = .92f; true }
                    )
                }
                .clickable(onClickLabel = if (!roomy) "Cambiar de lado" else if (expanded) "Plegar" else "Ver detalles",
                    role = Role.Button) { if (roomy) expanded = !expanded else right = !right }
            )
        }
    }
}

@Composable
internal fun MeterFace(
    sample: PerformanceReader.Sample?, history: List<Float>, expanded: Boolean, modifier: Modifier = Modifier
) {
    val shape = RoundedCornerShape(if (expanded) 18.dp else 14.dp)
    val motion = if (LocalAnimationsEnabled.current) Modifier.animateContentSize(tween(190)) else Modifier
    val font = LocalDensity.current.fontScale.coerceAtLeast(1f)
    Column(modifier.clip(shape).background(Color(0xf2121925)).border(1.dp,Color(0x405BE3C5),shape)
        .then(motion).width((if (expanded) 172.dp else 158.dp) * font)
        .heightIn(min = 48.dp).padding(horizontal = 10.dp, vertical = if(expanded) 10.dp else 7.dp),
        verticalArrangement = Arrangement.spacedBy(3.dp, Alignment.CenterVertically)) {
        val phoneCpu = when {
            sample?.deviceCpuUnavailable == true -> "N/D"
            else -> meterValue(sample?.deviceCpu, "%")
        }
        val ram = sample?.memory
        val appCpu = meterValue(sample?.cpuPercent, "%")
        val rss = meterValue(sample?.rssMiB, "MiB")
        if (!expanded) {
            CompactLine("", "Móvil", "Launcher")
            CompactLine("CPU", phoneCpu, appCpu)
            CompactLine("RAM", ram?.let { "${it.used} GiB" } ?: "—", rss)
        } else {
            MeterHeading("Móvil", iris)
            MeterLine("CPU total", phoneCpu, iris)
            MeterLine("RAM", ram?.let { "${it.used} / ${it.size} GiB" } ?: "—", iris)
            Spacer(Modifier.fillMaxWidth().height(1.dp).background(Color(0x33ffffff)))
            MeterHeading("Launcher", sea)
            MeterLine("CPU · 1 núcleo", appCpu, sea)
            Canvas(Modifier.fillMaxWidth().height(22.dp)) {
                val step = size.width / POINTS
                val top = maxOf(100f, history.maxOrNull() ?: 0f)
                for (i in 0 until POINTS) {
                    val x = step * (i + .5f)
                    val value = history.getOrNull(history.size - POINTS + i)
                    val h = ((value ?: 0f) / top * size.height).coerceIn(1.dp.toPx(), size.height)
                    drawLine(if (value == null) sea.copy(alpha=.18f) else sea, Offset(x,size.height-h),
                        Offset(x,size.height), step*.55f, StrokeCap.Round)
                }
            }
            MeterLine("RAM · RSS", rss, sea)
            MeterLine("Java", meterValue(sample?.heapMiB, "MiB"), Color(0xffBDCAD7))
        }
    }
}

private fun meterValue(value: Float?, unit: String) =
    if (value == null) "—" else meterNumber(value) + " " + unit

@Composable
private fun MeterHeading(name: String, tint: Color) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Canvas(Modifier.size(6.dp)) { drawCircle(tint) }
        Spacer(Modifier.width(6.dp))
        MeterText(name, snow, false)
    }
}

@Composable
private fun CompactLine(name: String, device: String, launcher: String) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.weight(3f)) { MeterText(name, snow, true) }
        Box(Modifier.weight(8f), contentAlignment = Alignment.CenterEnd) { MeterText(device, iris, name.isNotEmpty()) }
        Box(Modifier.weight(9f), contentAlignment = Alignment.CenterEnd) { MeterText(launcher, sea, name.isNotEmpty()) }
    }
}

@Composable
private fun MeterLine(key: String, value: String, tint: Color) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        MeterText(key, tint, true)
        MeterText(value, snow, true)
    }
}

@Composable
private fun MeterText(text: String, color: Color, mono: Boolean) {
    BasicText(text, maxLines = 1, softWrap = false, style = TextStyle(
        color = color, fontSize = if (mono) 11.sp else 12.sp, lineHeight = 14.sp,
        fontWeight = FontWeight.SemiBold, fontFamily = if (mono) FontFamily.Monospace else FontFamily.SansSerif
    ))
}
