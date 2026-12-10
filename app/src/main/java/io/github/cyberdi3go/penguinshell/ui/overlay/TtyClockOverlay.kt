/*
 * Terminal Launcher
 * Copyright (C) 2026 Terminal Launcher contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.cyberdi3go.penguinshell.ui.overlay

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.cyberdi3go.penguinshell.R
import io.github.cyberdi3go.penguinshell.ui.components.TermFont
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Paleta clásica de `tty-clock` (`-C green|amber|cyan|red|white|magenta|blue`). */
enum class TtyClockColor(val id: String, val color: Color) {
    GREEN("green", Color(0xFF3DDC84)),
    AMBER("amber", Color(0xFFFFB74D)),
    CYAN("cyan", Color(0xFF00E5FF)),
    RED("red", Color(0xFFFF5252)),
    WHITE("white", Color(0xFFF2F4F8)),
    MAGENTA("magenta", Color(0xFFF472B6)),
    BLUE("blue", Color(0xFF60A5FA));

    fun next(): TtyClockColor = entries[(ordinal + 1) % entries.size]

    companion object {
        fun fromName(raw: String): TtyClockColor = when (raw.trim().lowercase(Locale.US)) {
            "green", "2" -> GREEN
            "amber", "yellow", "3" -> AMBER
            "cyan", "6" -> CYAN
            "red", "1" -> RED
            "white", "7" -> WHITE
            "magenta", "5" -> MAGENTA
            "blue", "4" -> BLUE
            else -> GREEN
        }
    }
}

/**
 * Formateador puro de dígitos gigantes de bloques Unicode (`██`) en 5 filas para `tty-clock`.
 * 100 % JVM-testeable sin dependencias Android.
 */
object TtyClockFormatter {

    const val ROWS = 5
    const val DIGIT_WIDTH = 6
    const val COLON_WIDTH = 2

    private val DIGITS: Map<Char, List<String>> = mapOf(
        '0' to listOf(
            "██████",
            "██  ██",
            "██  ██",
            "██  ██",
            "██████",
        ),
        '1' to listOf(
            "    ██",
            "    ██",
            "    ██",
            "    ██",
            "    ██",
        ),
        '2' to listOf(
            "██████",
            "    ██",
            "██████",
            "██    ",
            "██████",
        ),
        '3' to listOf(
            "██████",
            "    ██",
            "██████",
            "    ██",
            "██████",
        ),
        '4' to listOf(
            "██  ██",
            "██  ██",
            "██████",
            "    ██",
            "    ██",
        ),
        '5' to listOf(
            "██████",
            "██    ",
            "██████",
            "    ██",
            "██████",
        ),
        '6' to listOf(
            "██████",
            "██    ",
            "██████",
            "██  ██",
            "██████",
        ),
        '7' to listOf(
            "██████",
            "    ██",
            "    ██",
            "    ██",
            "    ██",
        ),
        '8' to listOf(
            "██████",
            "██  ██",
            "██████",
            "██  ██",
            "██████",
        ),
        '9' to listOf(
            "██████",
            "██  ██",
            "██████",
            "    ██",
            "██████",
        ),
    )

    private val COLON_ON = listOf("  ", "██", "  ", "██", "  ")
    private val COLON_OFF = listOf("  ", "  ", "  ", "  ", "  ")

    fun glyphRows(ch: Char, colonVisible: Boolean = true): List<String> = when (ch) {
        ':' -> if (colonVisible) COLON_ON else COLON_OFF
        else -> DIGITS[ch] ?: DIGITS.getValue('0')
    }

    /** Convierte una hora `"HH:mm:ss"` en exactamente 5 filas de bloques Unicode `██`. */
    fun renderTimeLines(timeText: String, colonVisible: Boolean = true): List<String> {
        val glyphs = timeText.map { glyphRows(it, colonVisible) }
        return List(ROWS) { row ->
            glyphs.joinToString(" ") { it[row] }
        }
    }

    fun formatTime(millis: Long): String =
        SimpleDateFormat("HH:mm:ss", Locale.US).format(Date(millis))

    fun formatDate(millis: Long): String =
        SimpleDateFormat("yyyy-MM-dd · EEE", Locale.US).format(Date(millis))
}

/**
 * Reloj digital gigante estilo `tty-clock` en bloques Unicode (`██`) de 5 filas centrado
 * sobre negro OLED puro, con segundos parpadeando y fecha debajo.
 * Tocar pantalla o `c` rota el color; `q` / Esc / Atrás sale.
 */
@Composable
fun TtyClockOverlay(
    initialColor: String,
    onExit: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val keyboard = LocalSoftwareKeyboardController.current
    val focus = remember { FocusRequester() }
    val quitDesc = stringResource(R.string.ttyclock_exit_desc)

    var clockColor by remember(initialColor) { mutableStateOf(TtyClockColor.fromName(initialColor)) }
    var nowMillis by remember { mutableLongStateOf(System.currentTimeMillis()) }

    DisposableEffect(Unit) {
        keyboard?.hide()
        onDispose { }
    }

    LaunchedEffect(Unit) {
        runCatching { focus.requestFocus() }
    }

    LaunchedEffect(Unit) {
        while (isActive) {
            nowMillis = System.currentTimeMillis()
            val rem = 1000L - (nowMillis % 1000L)
            delay(rem.coerceIn(50L, 1000L))
        }
    }

    val timeStr = remember(nowMillis / 1000L) { TtyClockFormatter.formatTime(nowMillis) }
    val dateStr = remember(nowMillis / 60_000L) { TtyClockFormatter.formatDate(nowMillis) }
    val colonVisible = ((nowMillis / 1000L) % 2L) == 0L
    val blockLines = remember(timeStr, colonVisible) {
        TtyClockFormatter.renderTimeLines(timeStr, colonVisible)
    }

    val measurer = rememberTextMeasurer(cacheSize = 2)
    val refStyle = remember {
        TextStyle(fontFamily = TermFont, fontSize = 10.sp, lineHeight = 10.sp)
    }
    val refSample = remember { TtyClockFormatter.renderTimeLines("88:88:88", true).first() }
    val refWidthPx = remember(refStyle) {
        measurer.measure(refSample, refStyle).size.width.coerceAtLeast(1)
    }

    val hudStyle = remember {
        TextStyle(
            fontFamily = TermFont,
            fontSize = 12.sp,
            lineHeight = 16.sp,
            color = Color(0xFF7A8694),
        )
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Color.Black)
            .focusRequester(focus)
            .focusable()
            .onPreviewKeyEvent { e ->
                if (e.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                when {
                    e.key == Key.Q || e.key == Key.Escape || (e.isCtrlPressed && e.key == Key.C) -> {
                        onExit(); true
                    }
                    e.key == Key.C || e.key == Key.Spacebar -> {
                        clockColor = clockColor.next(); true
                    }
                    else -> false
                }
            }
            .pointerInput(Unit) {
                detectTapGestures(onTap = { clockColor = clockColor.next() })
            },
    ) {
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 14.dp, vertical = 48.dp),
            contentAlignment = Alignment.Center,
        ) {
            val targetPx = constraints.maxWidth * 0.92f
            val scale = (targetPx / refWidthPx.toFloat()).coerceIn(0.55f, 3.2f)
            val fontSp = (10f * scale).coerceIn(5.5f, 28f)
            val clockStyle = TextStyle(
                fontFamily = TermFont,
                fontSize = fontSp.sp,
                lineHeight = (fontSp * 1.04f).sp,
                color = clockColor.color,
            )
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                BasicText(
                    text = blockLines.joinToString("\n"),
                    style = clockStyle,
                    softWrap = false,
                )
                Spacer(Modifier.height(18.dp))
                BasicText(
                    text = dateStr,
                    style = TextStyle(
                        fontFamily = TermFont,
                        fontSize = (fontSp * 1.35f).coerceIn(13f, 20f).sp,
                        color = clockColor.color.copy(alpha = 0.78f),
                        fontWeight = FontWeight.Medium,
                    ),
                    maxLines = 1,
                )
            }
        }

        // Controles discretos abajo
        Row(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .background(Color(0xB3000000))
                .padding(horizontal = 12.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            BasicText(
                text = "[tap/c] ${clockColor.id}",
                style = hudStyle.copy(color = clockColor.color),
                modifier = Modifier
                    .heightIn(min = 38.dp)
                    .clickable(role = Role.Button) { clockColor = clockColor.next() }
                    .padding(horizontal = 8.dp, vertical = 10.dp),
            )
            BasicText(
                text = "[q] quit",
                style = hudStyle.copy(color = Color(0xFF3DDC84), fontWeight = FontWeight.Bold),
                modifier = Modifier
                    .heightIn(min = 38.dp)
                    .clickable(role = Role.Button) { onExit() }
                    .semantics { contentDescription = quitDesc }
                    .padding(horizontal = 8.dp, vertical = 10.dp),
            )
        }
    }
}
