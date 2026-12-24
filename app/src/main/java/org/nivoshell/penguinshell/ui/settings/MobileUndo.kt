// SPDX-License-Identifier: GPL-3.0-or-later
package org.nivoshell.penguinshell.ui.settings

import android.view.accessibility.AccessibilityManager
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay

/** Something that has just changed on Home, and how to put it back. */
@Immutable
internal class Undo(val text: String, val restore: () -> Unit)

/** A pill next to the thumb for a few seconds. Pull it down to send it away. */
@Composable
internal fun UndoPill(offer: Undo?, accent: Color, animated: Boolean, modifier: Modifier = Modifier, gone: () -> Unit) {
    val context = LocalContext.current
    val end by rememberUpdatedState(gone)
    LaunchedEffect(offer) {
        if (offer == null) return@LaunchedEffect
        val access = context.getSystemService(AccessibilityManager::class.java)
        // Android gives more time to whoever has asked for it.
        delay((access?.getRecommendedTimeoutMillis(SHOWN_MS,
            AccessibilityManager.FLAG_CONTENT_CONTROLS or AccessibilityManager.FLAG_CONTENT_TEXT) ?: SHOWN_MS).toLong())
        end()
    }
    AnimatedContent(offer, modifier, contentAlignment = Alignment.BottomCenter, transitionSpec = {
        val change = if (animated) (slideInVertically(GlassMotion.arrive()) { it } + fadeIn(GlassMotion.fade(true)) +
            scaleIn(GlassMotion.arrive(), initialScale = .86f)) togetherWith
            (fadeOut(GlassMotion.leave()) + slideOutVertically(GlassMotion.leave()) { it / 2 })
        else EnterTransition.None togetherWith ExitTransition.None
        change using null
    }, label = "Deshacer") { shown ->
        if (shown == null) Spacer(Modifier.fillMaxWidth()) else Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
            Row(Modifier.padding(horizontal = 16.dp, vertical = 10.dp).widthIn(max = 460.dp)
                .carried(rememberSheetMotion(dismiss = end)).sheet(RoundedCornerShape(24.dp), frosted = false)
                .background(Color.White.copy(alpha = .06f)).padding(start = 18.dp, end = 6.dp, top = 6.dp, bottom = 6.dp)
                .semantics { liveRegion = LiveRegionMode.Polite },
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                BasicText(shown.text, Modifier.weight(1f, fill = false), maxLines = 2, overflow = TextOverflow.Ellipsis,
                    style = TextStyle(color = GlassInk.text, fontSize = 15.sp, lineHeight = 20.sp, fontWeight = FontWeight.Medium))
                SheetButton("Deshacer", accent, {
                    end()
                    shown.restore()
                }, strong = true)
            }
        }
    }
}

private const val SHOWN_MS = 6_000
