// SPDX-License-Identifier: GPL-3.0-or-later
package org.nivoshell.penguinshell.ui.settings

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

private val lift = Shadow(Color.Black.copy(.45f), Offset(0f, 2f), 14f)

/** A large clock behind the icons. It changes once a minute and never while covered. */
@Composable
internal fun HomeClock(accent: Color, live: Boolean, modifier: Modifier = Modifier) {
    val reading = rememberClock(live)
    HomeClockFace(reading.value, reading.caption, accent, modifier)
}

@Composable
internal fun HomeClockFace(time: String, date: String, accent: Color, modifier: Modifier = Modifier) {
    BoxWithConstraints(modifier.fillMaxWidth().clearAndSetSemantics { contentDescription = "$time, $date" },
        contentAlignment = Alignment.Center) {
        // "a. m." and "p. m." go small, next to the date, where the day fits.
        val digits = time.takeWhile { it.isDigit() || it == ':' || it == '.' }.trimEnd('.')
        val half = time.drop(digits.length).trim()
        val size = with(LocalDensity.current) { minOf(maxWidth * .29f, 128.dp, LocalConfiguration.current.screenHeightDp.dp * .2f).toSp() }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            BasicText(digits, maxLines = 1, style = TextStyle(color = Color.White.copy(.92f), fontSize = size,
                lineHeight = size, letterSpacing = (-2).sp, fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.Thin,
                textAlign = TextAlign.Center, shadow = lift))
            BasicText(listOf(date, half).filter { it.isNotEmpty() }.joinToString(" · "), maxLines = 1,
                style = TextStyle(color = androidx.compose.ui.graphics.lerp(accent, Color.White, .35f), fontSize = 17.sp,
                    fontWeight = FontWeight.Medium, shadow = lift))
        }
    }
}

/** Only while Home has nothing but the launcher's own icons. */
@Composable
internal fun FirstSteps(up: String?, modifier: Modifier = Modifier) {
    Column(modifier.fillMaxWidth().padding(horizontal = 32.dp), horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp)) {
        BasicText(up ?: "Tu inicio está vacío", style = TextStyle(color = PanelInk, fontSize = 17.sp,
            fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center, shadow = lift))
        BasicText("Mantén pulsada una app para ponerla aquí o en un grupo.", style = TextStyle(color = PanelQuiet,
            fontSize = 14.sp, lineHeight = 19.sp, textAlign = TextAlign.Center, shadow = lift))
    }
}
