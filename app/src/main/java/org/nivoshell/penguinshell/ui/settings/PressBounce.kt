// SPDX-License-Identifier: GPL-3.0-or-later
package org.nivoshell.penguinshell.ui.settings

import android.view.HapticFeedbackConstants
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.SuspendingPointerInputModifierNode
import androidx.compose.ui.layout.Measurable
import androidx.compose.ui.layout.MeasureResult
import androidx.compose.ui.layout.MeasureScope
import androidx.compose.ui.node.*
import androidx.compose.ui.platform.InspectorInfo
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.Constraints
import kotlinx.coroutines.launch
import org.nivoshell.penguinshell.ui.LocalAnimationsEnabled

/** The vibration setting of the launcher. Android can still turn off every vibration by itself. */
internal val LocalTouchFeel = staticCompositionLocalOf { true }

/**
 * A control gives way under the finger and comes back with one soft rebound. A finished touch
 * also ticks. It only watches the finger, so the click, the focus and the scroll stay as they
 * are. Put it before the background of the control, so that all of it moves.
 */
internal fun Modifier.pressBounce(enabled: Boolean = true, depth: Float = .04f, tick: Boolean = true): Modifier =
    if (enabled) this then BounceElement(depth, tick) else this

private data class BounceElement(val depth: Float, val tick: Boolean) : ModifierNodeElement<BounceNode>() {
    override fun create() = BounceNode(depth, tick)
    override fun update(node: BounceNode) {
        node.depth = depth
        node.tick = tick
    }
    override fun InspectorInfo.inspectableProperties() { name = "pressBounce" }
}

private class BounceNode(var depth: Float, var tick: Boolean) : DelegatingNode(),
    LayoutModifierNode, CompositionLocalConsumerModifierNode {
    private val press = Animatable(0f)

    init {
        delegate(SuspendingPointerInputModifierNode {
            awaitEachGesture {
                awaitFirstDown(requireUnconsumed = false)
                val moving = currentValueOf(LocalAnimationsEnabled)
                if (moving) coroutineScope.launch { press.animateTo(1f, tween(80)) }
                val done = waitForUpOrCancellation() != null
                if (moving) coroutineScope.launch { press.animateTo(0f, spring(.44f, 520f)) }
                if (done && tick && currentValueOf(LocalTouchFeel))
                    currentValueOf(LocalView).performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
            }
        })
    }

    override fun MeasureScope.measure(measurable: Measurable, constraints: Constraints): MeasureResult {
        val placeable = measurable.measure(constraints)
        return layout(placeable.width, placeable.height) {
            placeable.placeWithLayer(0, 0) {
                scaleX = 1f - depth * press.value
                scaleY = scaleX
            }
        }
    }
}
