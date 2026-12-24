// SPDX-License-Identifier: GPL-3.0-or-later
package org.nivoshell.penguinshell.ui.settings

import android.view.HapticFeedbackConstants
import androidx.compose.animation.core.*
import androidx.compose.foundation.LocalOverscrollFactory
import androidx.compose.foundation.OverscrollEffect
import androidx.compose.foundation.OverscrollFactory
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.Measurable
import androidx.compose.ui.layout.MeasureResult
import androidx.compose.ui.layout.MeasureScope
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.node.DelegatableNode
import androidx.compose.ui.node.LayoutModifierNode
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import org.nivoshell.penguinshell.ui.LocalAnimationsEnabled
import kotlin.math.abs
import kotlin.math.sign

/** The rubber and the spring that every surface shares, so all of them feel like the same material. */
internal object Elastic {
    /** How much of the next step of a finger gets through after stretching [pull] of [reach]. */
    fun give(pull: Float, reach: Float): Float {
        if (reach <= 0f) return 0f
        val left = (1f - abs(pull) / reach).coerceIn(0f, 1f)
        return .55f * left * left
    }

    /** Where a body would come to rest if nothing held it. */
    fun rest(at: Float, velocity: Float) = at + velocity * .11f

    fun back(): AnimationSpec<Float> = spring(.62f, 380f, .5f)
}

/** How far the sheet on top has been pulled away, from 0 to 1. The page behind comes into focus with it. */
internal val LocalGlassPull = staticCompositionLocalOf { mutableFloatStateOf(0f) }

/** The end of every list gives way under the finger, and a fling that reaches it bounces once. */
@Composable
internal fun ElasticEdges(content: @Composable () -> Unit) {
    if (!LocalAnimationsEnabled.current) return content()
    val density = LocalDensity.current.density
    val factory = remember(density) { ElasticEdgeFactory(density) }
    CompositionLocalProvider(LocalOverscrollFactory provides factory, content)
}

private data class ElasticEdgeFactory(val density: Float) : OverscrollFactory {
    override fun createOverscrollEffect(): OverscrollEffect = ElasticEdge(92 * density)
}

internal class ElasticEdge(private val reach: Float) : OverscrollEffect {
    private var pull by mutableStateOf(Offset.Zero)

    override val isInProgress get() = pull != Offset.Zero

    override val node: DelegatableNode = object : Modifier.Node(), LayoutModifierNode {
        override fun MeasureScope.measure(measurable: Measurable, constraints: Constraints): MeasureResult {
            val body = measurable.measure(constraints)
            return layout(body.width, body.height) {
                body.placeWithLayer(0, 0) {
                    translationX = pull.x
                    translationY = pull.y
                }
            }
        }
    }

    override fun applyToScroll(delta: Offset, source: NestedScrollSource, performScroll: (Offset) -> Offset): Offset {
        // First undo the stretch, then scroll, and stretch with what is left.
        val undone = Offset(undo(pull.x, delta.x), undo(pull.y, delta.y))
        if (undone != Offset.Zero) pull += undone
        val asked = delta - undone
        val moved = performScroll(asked)
        val left = asked - moved
        if (source == NestedScrollSource.UserInput) {
            val more = Offset(if (abs(left.x) > .5f) left.x * Elastic.give(pull.x, reach) else 0f,
                if (abs(left.y) > .5f) left.y * Elastic.give(pull.y, reach) else 0f)
            if (more != Offset.Zero) {
                pull += more
                return delta
            }
        }
        return undone + moved
    }

    private fun undo(pull: Float, delta: Float) =
        if (pull == 0f || delta == 0f || sign(pull) == sign(delta)) 0f else if (abs(delta) > abs(pull)) -pull else delta

    override suspend fun applyToFling(velocity: Velocity, performFling: suspend (Velocity) -> Velocity) {
        val left = if (pull != Offset.Zero) velocity else velocity - performFling(velocity)
        val push = Offset(left.x, left.y) * .22f
        if (pull == Offset.Zero && push.getDistance() < reach) return
        val limit = reach * 11
        animate(Offset.VectorConverter, pull, Offset.Zero,
            Offset(push.x.coerceIn(-limit, limit), push.y.coerceIn(-limit, limit)), spring(.74f, 340f, Offset(.5f, .5f))) { at, _ -> pull = at }
        pull = Offset.Zero
    }
}

/**
 * A sheet that the finger can carry. It follows downwards, stretches a little upwards, keeps the
 * speed of the finger when it lets go and can be caught again halfway. Without [dismiss] it always
 * comes back.
 */
@Stable
internal class SheetMotion(private val scope: CoroutineScope, private val density: Float, private val focus: MutableFloatState) {
    var offset by mutableFloatStateOf(0f)
        private set
    var dismiss: (() -> Unit)? = null
    var animated = true
    /** False where the host removes the sheet at once. Then it leaves the screen before asking. */
    var hostAnimates = true
    var tick: () -> Unit = {}
    var height = 0
    private var motion: Job? = null
    private var leaving = false
    private var past = false
    // How far this stroke has moved the list. Coming back to its top must not close the sheet by accident.
    private var travelled = 0f

    private val far get() = (height * .30f).coerceIn(72 * density, 190 * density)
    /** 0 at rest, 1 where letting go closes the sheet. */
    val pulled get() = (offset / far).coerceIn(0f, 1f)
    private val way get() = maxOf(height * .6f, 240 * density)
    /** It fades on the way out, past the point of no return. */
    val gone get() = ((offset - far) / way).coerceIn(0f, 1f)

    private fun put(value: Float) {
        offset = value
        focus.floatValue = pulled
    }

    fun drag(delta: Float) {
        if (leaving || delta == 0f) return
        motion?.cancel()
        val free = dismiss != null
        // Towards its place the sheet follows the finger exactly.
        val next = when {
            offset > 0f && delta < 0f -> maxOf(0f, offset + delta)
            offset < 0f && delta > 0f -> minOf(0f, offset + delta)
            delta > 0f && free -> offset + delta
            else -> offset + delta * Elastic.give(offset, 74 * density)
        }
        put(next)
        val now = free && pulled >= 1f
        if (now != past) {
            past = now
            tick()
        }
    }

    fun letGo(velocity: Float) {
        if (leaving) return
        val close = dismiss
        past = false
        if (close != null && offset > 6 * density && Elastic.rest(offset, velocity) > far) leave(velocity, close)
        else if (offset != 0f) settle(velocity)
    }

    private fun settle(velocity: Float) {
        motion?.cancel()
        if (!animated) return put(0f)
        motion = scope.launch {
            animate(offset, 0f, velocity.coerceIn(-5200 * density, 5200 * density), Elastic.back()) { at, _ -> put(at) }
            put(0f)
        }
    }

    private fun leave(velocity: Float, close: () -> Unit) {
        motion?.cancel()
        if (!animated) {
            close()
            put(0f)
            return
        }
        leaving = true
        if (hostAnimates) close()
        motion = scope.launch {
            val end = maxOf(offset, far + way)
            animate(offset, end, maxOf(velocity, 1200 * density), spring(1f, 260f, 6 * density)) { at, _ -> put(at) }
            if (!hostAnimates) close()
            // Still here: the host kept the sheet, so it comes back to its place.
            withFrameNanos { }
            withFrameNanos { }
            leaving = false
            settle(0f)
        }
    }

    val connection = object : NestedScrollConnection {
        override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
            val y = available.y
            if (source != NestedScrollSource.UserInput || offset == 0f || y == 0f || sign(offset) == sign(y)) return Offset.Zero
            val before = offset
            drag(y)
            return Offset(0f, offset - before)
        }

        // Only downwards. The other end of the list stretches by itself.
        override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
            if (source != NestedScrollSource.UserInput) return Offset.Zero
            travelled += abs(consumed.y)
            if (available.y <= 0f || travelled > 12 * density) return Offset.Zero
            drag(available.y)
            return Offset(0f, available.y)
        }

        override suspend fun onPreFling(available: Velocity): Velocity {
            travelled = 0f
            if (offset == 0f || leaving) return Velocity.Zero
            letGo(available.y)
            return Velocity(0f, available.y)
        }
    }
}

@Composable
internal fun rememberSheetMotion(hostAnimates: Boolean = true, dismiss: (() -> Unit)?): SheetMotion {
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current.density
    val focus = LocalGlassPull.current
    val view = LocalView.current
    val feel = LocalTouchFeel.current
    val motion = remember(scope, density, focus) { SheetMotion(scope, density, focus) }
    SideEffect {
        motion.dismiss = dismiss
        motion.hostAnimates = hostAnimates
        motion.tick = { if (feel) view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK) }
    }
    motion.animated = LocalAnimationsEnabled.current
    DisposableEffect(motion) { onDispose { focus.floatValue = 0f } }
    return motion
}

/** A page can ask to stay while there is something half written in it. */
internal val LocalSheetHold = staticCompositionLocalOf<MutableState<Boolean>?> { null }

/** Goes before the background of the sheet, so that all of it moves. A whole [page] rounds its corners as it leaves the edges. */
internal fun Modifier.carried(motion: SheetMotion, page: Boolean = false): Modifier = composed {
    onSizeChanged { motion.height = it.height }
        .draggable(rememberDraggableState(motion::drag), Orientation.Vertical, startDragImmediately = false,
            onDragStopped = { motion.letGo(it) })
        .graphicsLayer {
            translationY = motion.offset
            val t = motion.pulled
            scaleX = 1f - (if (page) .035f else .05f) * t
            scaleY = scaleX
            alpha = 1f - motion.gone
            if (page && motion.offset != 0f) {
                shape = RoundedCornerShape((30.dp.toPx() * (3f * t).coerceAtMost(1f)))
                clip = true
            }
        }
        .nestedScroll(motion.connection)
}
