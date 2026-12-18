// SPDX-License-Identifier: GPL-3.0-or-later
package org.nivoshell.penguinshell.ui.settings

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.border
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.CompletableDeferred
import kotlin.math.roundToInt

/** The existing clickable/selectable node owns focus. Do not add a second tab stop. */
internal fun Modifier.studioFocus(
    shape: Shape = RoundedCornerShape(14.dp),
    ink: Color? = null
): Modifier = composed {
    var focused by remember { mutableStateOf(false) }
    onFocusChanged { focused = it.isFocused }
        .then(if (focused) Modifier.border(2.dp, ink ?: LocalTint.current, shape) else Modifier)
}

/** Search jumps are scoped to one visit. A later resize or a settings change must
 * never pull the user back to the search match after they have scrolled away. */
internal class StudioJump(val section: StudioSection, val scroll: ScrollState) {
    val top = CompletableDeferred<Int>()
}

internal val LocalStudioJump = staticCompositionLocalOf<StudioJump?> { null }

internal fun Modifier.studioAnchor(section: StudioSection?, shape: Shape): Modifier = composed {
    val jump = LocalStudioJump.current
    if (jump == null || jump.section != section) return@composed this
    LaunchedEffect(jump) { jump.scroll.scrollTo(jump.top.await()) }
    border(2.dp, LocalTint.current.copy(alpha = .64f), shape)
        .onPlaced { coordinates ->
            if (!jump.top.isCompleted) {
                jump.top.complete(coordinates.positionInParent().y.roundToInt().coerceAtLeast(0))
            }
        }
}
