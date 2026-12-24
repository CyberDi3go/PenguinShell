// SPDX-License-Identifier: GPL-3.0-or-later
package org.nivoshell.penguinshell.ui.settings

import android.view.MotionEvent
import android.view.accessibility.AccessibilityManager
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.key.*
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import kotlin.math.roundToInt
import kotlinx.coroutines.delay
import org.nivoshell.penguinshell.api.TerminalSettings
import org.nivoshell.penguinshell.data.ConfigSchema
import org.nivoshell.penguinshell.ui.LocalAnimationsEnabled
import org.nivoshell.penguinshell.ui.TerminalViewModel
import org.nivoshell.penguinshell.ui.mobile.Flow
import org.nivoshell.penguinshell.ui.terminal.powerSaver

/** A short, local experiment. No launcher actions, background sensors or permanent clock. */
@Composable
internal fun MobilePreview(
    saved: Int, gravity: Boolean, draft: Int?,
    intensity: Int = 100, pauseOnSaver: Boolean = false, reduceFps: Boolean = false, elasticity: Int = 0,
    lively: Boolean = false, physics: Boolean = true,
) {
    val accent = LocalTint.current
    val resources = LocalContext.current.resources
    val marks = remember(resources, LocalDensity.current, accent) {
        val icons = mobileMarks(resources, accent.toArgb())
        sampleIds.map { icons.getValue(it) }
    }
    val motion = LocalAnimationsEnabled.current && !LocalInspectionMode.current && !touchExploration()
    var visible by remember { mutableStateOf(false) }
    val active = motion && visible && LocalWindowInfo.current.isWindowFocused && resumedPreview()
    val saving = motion && powerSaver()
    val enabled = active && physics && !(saving && pauseOnSaver)
    val sample = remember(gravity, physics) { MotionSample(gravity && physics, physics) }
    val value = draft ?: saved
    val diameter = animateFloatAsState(value.toFloat(),
        if (enabled && draft == null) tween(145) else snap(), label = "Diámetro")

    LaunchedEffect(sample, sample.playing, enabled, saving, reduceFps) {
        if (!enabled) sample.stop()
        if (!sample.playing) return@LaunchedEffect
        var last = withFrameNanos { it }
        val frameNs = if (saving && reduceFps) 32_000_000L else 15_800_000L
        while (sample.playing) {
            if (saving && reduceFps) delay(18)
            withFrameNanos { now ->
                if (now - last >= frameNs) {
                    sample.advance((now - last) * 1e-9f)
                    last = now
                }
            }
        }
    }

    Box(Modifier.fillMaxWidth()) {
        Canvas(Modifier.fillMaxWidth().height(232.dp)
            .onGloballyPositioned { visible = it.boundsInWindow().height > 0f }
            .clip(RoundedCornerShape(18.dp))
            .drawWithCache {
                val sky = Brush.radialGradient(
                    listOf(accent.copy(alpha = .085f), Color.Transparent),
                    center = Offset(size.width * .32f, 0f), radius = size.maxDimension.coerceAtLeast(1f)
                )
                onDrawBehind {
                    drawRect(Color(0xff04080e))
                    drawRect(sky)
                }
            }
            .then(if (enabled) Modifier.flickPreview(sample) else Modifier)
        ) {
            // Only drawing observes frame updates. The slider and settings stay out of the frame loop.
            val softness = elasticity * .01f
            sample.layout(size.width / density, size.height / density, diameter.value, intensity, softness, !lively)
            drawIntoCanvas { canvas ->
                val native = canvas.nativeCanvas
                for (i in marks.indices) {
                    val item = sample.items[i]
                    val cx = item.x * density
                    val cy = item.y * density
                    val half = item.size * .5f * density
                    if (sample.held == i) {
                        // The same soft light as on Home, without an edge.
                        val reach = half * 2.1f
                        drawCircle(Brush.radialGradient(listOf(accent.copy(alpha = .42f), accent.copy(alpha = .14f), Color.Transparent),
                            Offset(cx, cy), reach), reach, Offset(cx, cy))
                    }
                    val radius = half.roundToInt()
                    val mark = marks[i]
                    native.save()
                    native.translate(cx, cy)
                    if (motion && softness > 0f) {
                        val axis = item.squashAxis() * 57.29578f
                        native.rotate(axis)
                        native.scale(item.squashAlong(softness), item.squashAcross(softness))
                        native.rotate(-axis)
                    }
                    if (motion && (lively || gravity) && item.a != 0f) native.rotate(item.a * 57.29578f)
                    mark.setBounds(-radius, -radius, radius, radius)
                    mark.draw(native)
                    native.restore()
                }
            }
        }
        Box(Modifier.align(androidx.compose.ui.Alignment.BottomEnd).padding(6.dp)) {
            if (motion && physics && !(saving && pauseOnSaver)) {
                val label = if (sample.playing) "Pausar vista previa" else "Probar movimiento"
                Canvas(Modifier.size(48.dp).clip(CircleShape).studioFocus(CircleShape)
                    .semantics { contentDescription = label }
                    .clickable(enabled = enabled, role = Role.Button) {
                        if (sample.playing) sample.stop() else sample.launch()
                    }
                ) {
                    drawCircle(accent.copy(alpha = .14f), 17.dp.toPx())
                    if (sample.playing) {
                        for (i in -1..1 step 2) {
                            val x = center.x + i * 3.dp.toPx()
                            drawLine(accent, Offset(x, center.y - 5.dp.toPx()), Offset(x, center.y + 5.dp.toPx()),
                                3.dp.toPx(), StrokeCap.Round)
                        }
                    } else {
                        drawPath(Path().apply {
                            moveTo(center.x - 4.dp.toPx(), center.y - 6.dp.toPx())
                            lineTo(center.x + 6.dp.toPx(), center.y)
                            lineTo(center.x - 4.dp.toPx(), center.y + 6.dp.toPx())
                            close()
                        }, accent)
                    }
                }
            }
        }
    }
}

@Composable
private fun resumedPreview(): Boolean {
    val state by LocalLifecycleOwner.current.lifecycle.currentStateFlow.collectAsState()
    return state == Lifecycle.State.RESUMED
}

@Composable
private fun touchExploration(): Boolean {
    val manager = LocalContext.current.getSystemService(AccessibilityManager::class.java) ?: return false
    var exploring by remember(manager) { mutableStateOf(manager.isTouchExplorationEnabled) }
    DisposableEffect(manager) {
        val listener = AccessibilityManager.TouchExplorationStateChangeListener { exploring = it }
        manager.addTouchExplorationStateChangeListener(listener)
        onDispose { manager.removeTouchExplorationStateChangeListener(listener) }
    }
    return exploring
}

private val sampleIds = listOf("terminal", "debian", "drawer", "wrench")

/** All coordinates, dimensions and velocities use the same dp units as FloatingHome. */
internal class MotionSample(private val gravity: Boolean, physics: Boolean = true) {
    private val world = Flow().apply {
        setPhysics(physics)
        setGravity(gravity)
        sync(sampleIds)
    }
    val items = sampleIds.map { world.get(it) }
    private var frame by mutableIntStateOf(0)
    private var remaining = 0f
    private var elapsed = 0f
    private var width = 0f
    private var height = 0f
    private var diameter = 0f
    private var intensity = 100
    var held by mutableIntStateOf(-1)
        private set
    var playing by mutableStateOf(false)
        private set

    fun layout(w: Float, h: Float, d: Float, intensity: Int, softness: Float = 0f, calm: Boolean = false) {
        frame // Register the draw phase as the sole observer.
        world.setSoftness(softness)
        world.setCalm(calm)
        if (this.intensity != intensity) {
            this.intensity = intensity
            world.setIntensity(intensity * .01f)
        }
        if (w <= 0f || h <= 0f) return
        if (w == width && h == height && d == diameter) return
        width = w
        height = h
        diameter = d
        world.resize(w, h)
        world.setSize(d)
        // Resizing the world clears its pointer. Keep a live drag attached.
        if (held >= 0) world.grab(sampleIds[held])
        if (gravity && !playing && held < 0) {
            // Show a settled pile immediately, even when animations are disabled.
            val size = items[0].size
            val pad = minOf(9f, minOf(w, h) * .04f)
            val pitch = Flow.pitch(size)
            val columns = (1 + ((w - 2*pad - size) / pitch).toInt()).coerceIn(1, items.size)
            val floor = h - pad - size * .5f
            for (i in items.indices) {
                // In a 3+1 pile the top disc rests in a valley, never above a gap.
                val secondTier = columns == 3 && i == 3
                val col = if (secondTier) .5f else (i % columns).toFloat()
                val row = if (secondTier) .8660254f else (i / columns).toFloat()
                items[i].x = w * .5f + (col - (columns - 1) * .5f) * pitch
                items[i].y = floor - row * pitch
            }
            world.resetMotion()
        }
    }

    fun hit(x: Float, y: Float): Int {
        var index = -1
        var nearest = Float.POSITIVE_INFINITY
        for (i in items.indices) {
            val item = items[i]
            val dx = x - item.x
            val dy = y - item.y
            val distance = dx*dx + dy*dy
            val target = maxOf(24f, item.size * .5f)
            if (distance <= target * target && distance < nearest) {
                nearest = distance
                index = i
            }
        }
        return index
    }

    private fun wake() {
        remaining = 4f
        playing = true
        frame++
    }

    fun grab(i: Int) {
        if (i !in items.indices) return
        held = i
        world.grab(sampleIds[i])
    }

    fun move(x: Float, y: Float, dt: Float) {
        if (held < 0) return
        world.drag(x, y, dt)
        wake()
    }

    fun tap() {
        if (held < 0) return
        val item = items[held]
        release(if (item.x < width * .5f) 315f else -315f,
            if (gravity) -660f else if (item.y > height * .5f) -215f else 215f)
    }

    fun release(vx: Float, vy: Float) {
        if (held < 0) return
        if (vx*vx + vy*vy < 70f*70f) world.release(0f, 0f)
        else world.release(vx.coerceIn(-2600f, 2600f), vy.coerceIn(-2600f, 2600f))
        held = -1
        wake()
    }

    fun launch() {
        if (held >= 0) return
        world.kick(if (items.first().x < width * .5f) 315f else -315f, if (gravity) -660f else -215f)
        wake()
    }

    fun stop() {
        world.resetMotion()
        held = -1
        remaining = 0f
        playing = false
    }

    fun advance(delta: Float) {
        if (!playing || !delta.isFinite() || delta <= 0f) return
        remaining -= delta
        // The last 350 ms ease to a still preview, even in floating mode.
        val t = (remaining / .35f).coerceIn(0f, 1f)
        val dt = delta.coerceIn(0f, .08f) * t*t*(3 - 2*t)
        elapsed += dt
        world.step(dt, elapsed, 0f, if (gravity) 1f else 0f, false)
        frame++
        if (remaining <= 0f || world.isSleeping) {
            if (held < 0) stop() else playing = false
        }
    }
}

/** Only an icon can claim a drag. A swipe on the rest of the preview scrolls the page. */
private fun Modifier.flickPreview(scene: MotionSample): Modifier = pointerInput(scene) {
    val tracker = VelocityTracker()
    awaitEachGesture {
        val down = awaitFirstDown()
        val index = scene.hit(down.position.x / density, down.position.y / density)
        if (index < 0) return@awaitEachGesture
        down.consume()
        val item = scene.items[index]
        val x = item.x
        val y = item.y
        val slop = viewConfiguration.touchSlop
        var last = down.uptimeMillis
        var lastMovement = last
        tracker.resetTracking()
        tracker.addPosition(last, down.position)
        scene.grab(index)
        try {
            var dragged = false
            while (true) {
                val event = awaitPointerEvent()
                if (event.motionEvent?.actionMasked == MotionEvent.ACTION_CANCEL) break
                val change = event.changes.singleOrNull() ?: break
                if (change.id != down.id || change.isConsumed) break
                val delta = change.position - down.position
                tracker.addPosition(change.uptimeMillis, change.position)
                if (delta.getDistance() > slop) dragged = true
                if (dragged && change.position != change.previousPosition) {
                    lastMovement = change.uptimeMillis
                    scene.move(x + delta.x / density, y + delta.y / density,
                        (change.uptimeMillis - last).coerceAtLeast(1L) * .001f)
                }
                last = change.uptimeMillis
                if (!change.pressed) {
                    if (dragged) {
                        val v = tracker.calculateVelocity()
                        if (change.uptimeMillis - lastMovement > 90) scene.release(0f, 0f)
                        else scene.release(v.x / density, v.y / density)
                    } else scene.tap()
                    change.consume()
                    break
                }
                if (dragged) change.consume()
            }
        } finally {
            if (scene.held == index) scene.stop()
        }
    }
}

@Composable
internal fun MobileMotionControls(vm: TerminalViewModel, s: TerminalSettings) {
    MotionSlider("Intensidad del movimiento", s.mobileIntensity, ConfigSchema.MOBILE_INTENSITIES,
        "Velocidad al flotar y fuerza de los impulsos.") { speed ->
        vm.updateSettings { it.copy(mobileIntensity = speed) }
    }
    MotionSlider("Sensibilidad al agitar", s.mobileShakeSensitivity, ConfigSchema.SHAKE_SENSITIVITY,
        "Bájala si saltan al caminar. Al 0 % no responden a sacudidas.") { sensitivity ->
        vm.updateSettings { it.copy(mobileShakeSensitivity = sensitivity) }
    }
}

@Composable
internal fun MotionSlider(title: String, saved: Int, range: IntRange, hint: String, save: (Int) -> Unit) {
    var draft by remember(saved) { mutableStateOf<Int?>(null) }
    ValueSlider(title, saved, " %", range, draft, { draft = it }, hint, save)
}

/** Title, value, slider and an optional note. Every slider in the settings has this shape. */
@Composable
internal fun ValueSlider(
    title: String, saved: Int, unit: String, range: IntRange, draft: Int?, preview: (Int?) -> Unit,
    hint: String? = null, save: (Int) -> Unit
) {
    val value = draft ?: saved
    Column(Modifier.fillMaxWidth()) {
        Row(Modifier.fillMaxWidth().clearAndSetSemantics { }, verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
            Type(title, 15, modifier = Modifier.weight(1f))
            Type("$value$unit", 14, GlassInk.soft, modifier = Modifier.padding(start = 12.dp))
        }
        MobileSlider(title, value, unit, range, draft, preview) { next ->
            preview(null)
            if (next != saved) save(next)
        }
        if (hint != null) Type(hint, 13, GlassInk.soft)
    }
}

@Composable
internal fun MobileSlider(
    title: String, value: Int, unit: String, range: IntRange, draft: Int?,
    preview: (Int?) -> Unit, modifier: Modifier = Modifier, save: (Int) -> Unit
) {
    // A drag previews in memory. Persist once on release, never on a cancelled scroll.
    val accent = LocalTint.current
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val inset = with(LocalDensity.current) { 12.dp.toPx() }
    val onPreview by rememberUpdatedState(preview)
    val onSave by rememberUpdatedState(save)
    fun at(x: Float, width: Int): Int {
        val offset = (if (rtl) width - x else x) - inset
        val progress = (offset / (width - 2*inset).coerceAtLeast(1f)).coerceIn(0f, 1f)
        return range.first + (progress * (range.last - range.first)).roundToInt()
    }
    val position = animateFloatAsState(value.toFloat(),
        if (LocalAnimationsEnabled.current && draft == null) tween(145) else snap(), label = title)
    Canvas(modifier.fillMaxWidth().height(48.dp)
        .onKeyEvent { e ->
            val delta = when (e.key) {
                Key.DirectionLeft -> if (rtl) 1 else -1
                Key.DirectionRight -> if (rtl) -1 else 1
                else -> return@onKeyEvent false
            }
            if (e.type == KeyEventType.KeyDown) onSave((value + delta).coerceIn(range))
            true
        }.focusable()
        .semantics {
            contentDescription = title
            stateDescription = "$value$unit"
            progressBarRangeInfo = ProgressBarRangeInfo(value.toFloat(),
                range.first.toFloat()..range.last.toFloat(), range.last - range.first - 1)
            setProgress { requested ->
                if (!requested.isFinite()) return@setProgress false
                val next = requested.roundToInt().coerceIn(range)
                if (next != value) onSave(next)
                next != value
            }
        }
        .pointerInput(rtl, inset) { detectTapGestures { onSave(at(it.x, size.width)) } }
        .pointerInput(rtl, inset) {
            var pending: Int? = null
            detectHorizontalDragGestures(
                onDragStart = { pending = null },
                onDragEnd = { pending?.let(onSave) },
                onDragCancel = { onPreview(null) }
            ) { change, _ ->
                pending = at(change.position.x, size.width)
                onPreview(pending)
            }
        }) {
        val progress = ((position.value - range.first) / (range.last - range.first)).coerceIn(0f, 1f)
        val pad = minOf(inset, size.width * .5f)
        val first = Offset(if (rtl) size.width - pad else pad, center.y)
        val last = Offset(size.width - first.x, center.y)
        val thumb = first + (last - first) * progress
        drawLine(Color.White.copy(alpha = .14f), first, last, 4.dp.toPx(), StrokeCap.Round)
        drawLine(accent, first, thumb, 4.dp.toPx(), StrokeCap.Round)
        drawCircle(accent, 9.dp.toPx(), thumb)
    }
}
