// SPDX-License-Identifier: GPL-3.0-or-later
package org.nivoshell.penguinshell.ui.settings

import android.graphics.Paint
import android.graphics.Typeface
import android.view.HapticFeedbackConstants
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.foundation.Canvas
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.lerp
import java.util.Locale
import kotlin.math.ceil
import kotlin.math.roundToInt
import org.nivoshell.penguinshell.core.AppMatcher.App

/** The apps of the drawer by first letter. Everything that is not a letter goes under '#'. */
internal class AppLetters(apps: List<App>) {
    private val groups: Map<Char, Set<String>> = apps.groupBy(::of).toSortedMap(
        compareBy<Char> { it == OTHER }.thenBy { it }).mapValues { (_, list) -> list.mapTo(HashSet()) { it.packageName } }

    val all: List<Char> = groups.keys.toList()

    operator fun get(letter: Char): Set<String> = groups[letter].orEmpty()

    companion object {
        const val OTHER = '#'

        fun of(app: App): Char {
            val first = app.normalized.firstOrNull { it.isLetterOrDigit() } ?: return OTHER
            return if (first.isLetter()) first.titlecase(Locale.ROOT).first() else OTHER
        }

        fun sorted(apps: List<App>): List<App> =
            apps.sortedWith(compareBy<App> { of(it) == OTHER }.thenBy { it.normalized }.thenBy { it.packageName })

        /** Letter under the finger. Outside the strip the nearest end answers. */
        fun at(y: Float, height: Float, count: Int): Int =
            if (count <= 0 || height <= 0) -1 else (y / height * count).toInt().coerceIn(0, count - 1)
    }
}

internal val RAIL_WIDTH = 28.dp

/**
 * A strip of letters for one thumb. The chosen letter shows next to it. [onPick] gets the letter while the finger moves and null at the end.
 */
@Composable
internal fun LetterRail(
    letters: List<Char>, accent: Color, animated: Boolean, haptic: Boolean,
    modifier: Modifier = Modifier, onPick: (Char?) -> Unit
) {
    if (letters.size < 4) return
    val view = LocalView.current
    val pick by rememberUpdatedState(onPick)
    val buzz by rememberUpdatedState(haptic)
    var held by remember(letters) { mutableIntStateOf(-1) }
    var last by remember(letters) { mutableIntStateOf(0) }
    val out = animateFloatAsState(if (held >= 0) 1f else 0f, label = "Letra",
        animationSpec = if (animated) tween(if (held >= 0) 110 else 190) else snap())
    val ink = remember {
        Paint(Paint.ANTI_ALIAS_FLAG or Paint.SUBPIXEL_TEXT_FLAG).apply {
            textAlign = Paint.Align.CENTER
            typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
        }
    }
    fun select(index: Int) {
        if (index == held || index !in letters.indices) return
        held = index
        last = index
        if (buzz) view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
        pick(letters[index])
    }
    Box(modifier.width(RAIL_WIDTH).heightIn(max = (letters.size * 19).dp)
        .semantics {
            contentDescription = "Saltar a una letra"
            stateDescription = letters[last].toString()
            progressBarRangeInfo = ProgressBarRangeInfo(last.toFloat(), 0f..letters.lastIndex.toFloat(), letters.size - 2)
            setProgress { value ->
                select(value.roundToInt())
                held = -1
                true
            }
        }
        .pointerInput(letters) {
            awaitEachGesture {
                val down = awaitFirstDown()
                down.consume()
                try {
                    select(AppLetters.at(down.position.y, size.height.toFloat(), letters.size))
                    while (true) {
                        val event = awaitPointerEvent()
                        val change = event.changes.firstOrNull { it.id == down.id } ?: break
                        change.consume()
                        if (!change.pressed) break
                        select(AppLetters.at(change.position.y, size.height.toFloat(), letters.size))
                    }
                } finally {
                    held = -1
                    pick(null)
                }
            }
        }
        .fillMaxHeight()
        .drawBehind {
            val cell = size.height / letters.size
            val text = minOf(11.5.dp.toPx(), maxOf(cell * .82f, 9.dp.toPx()))
            // A short screen shows every other letter. The finger still reaches all of them.
            val every = ceil(text * 1.12f / cell).toInt().coerceAtLeast(1)
            val shown = out.value
            drawIntoCanvas { canvas ->
                val native = canvas.nativeCanvas
                for (i in letters.indices) {
                    val gap = kotlin.math.abs(i - last)
                    if (i % every != 0 && !(shown > 0 && gap == 0)) continue
                    val near = shown * (1 - gap / 4f).coerceAtLeast(0f)
                    ink.textSize = text
                    ink.color = (if (gap == 0 && shown > .3f) accent else Color(0xffe3ebf8))
                        .copy(alpha = lerp(.62f, 1f, near)).toArgb()
                    val y = cell * (i + .5f)
                    native.drawText(letters[i].toString(), size.width * .5f,
                        y - (ink.ascent() + ink.descent()) * .5f, ink)
                }
                if (shown > .01f) {
                    val r = 27.dp.toPx()
                    val center = Offset(-44.dp.toPx(),
                        (cell * (last + .5f)).coerceIn(minOf(r, size.height / 2), maxOf(size.height - r, size.height / 2)))
                    drawCircle(Color(0xff1a2536), r, center, alpha = .94f * shown)
                    ink.textSize = 27.dp.toPx()
                    ink.color = Color.White.copy(alpha = shown).toArgb()
                    native.drawText(letters[last].toString(), center.x,
                        center.y - (ink.ascent() + ink.descent()) * .5f, ink)
                }
            }
        })
}

/** Balls on one page of the floating drawer: four by five on a phone, more on a tablet. */
internal fun drawerPage(widthDp: Int, heightDp: Int): Int =
    ((widthDp - 28).coerceAtLeast(200) / 92 * ((heightDp - 90).coerceAtLeast(150) / 132)).coerceIn(6, 60) - 2

/** Where the user is among the pages. A screen reader can turn them from here. */
@Composable
internal fun PageDots(count: Int, page: Int, modifier: Modifier, go: (Int) -> Unit) {
    Canvas(modifier.size((count * 14).dp, 18.dp).semantics {
        contentDescription = "Página"
        stateDescription = "${page + 1} de $count"
        progressBarRangeInfo = ProgressBarRangeInfo(page.toFloat(), 0f..(count - 1).toFloat(), (count - 2).coerceAtLeast(0))
        setProgress { value -> go(value.roundToInt().coerceIn(0, count - 1)); true }
    }) {
        for (i in 0 until count) drawCircle(Color.White.copy(if (i == page) .9f else .32f), (if (i == page) 3f else 2.4f) * density,
            Offset((i + .5f) * 14 * density, size.height / 2))
    }
}
