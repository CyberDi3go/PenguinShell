/*
 * Terminal Launcher
 * Copyright (C) 2026 Terminal Launcher contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.cyberdi3go.penguinshell.ui.manual

import androidx.compose.ui.text.style.TextIndent
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.cyberdi3go.penguinshell.R
import io.github.cyberdi3go.penguinshell.ui.ansi.AnsiParser
import io.github.cyberdi3go.penguinshell.ui.components.TermFont
import io.github.cyberdi3go.penguinshell.ui.components.TermTopBar
import io.github.cyberdi3go.penguinshell.ui.theme.TerminalTheme

/** Pantalla de manual/ayuda. [text] lo aporta LOGICA (puede llevar ANSI). */
/** Sangría de las líneas partidas: nombre de comando (14) + 2 espacios. */
private const val HANGING_INDENT_CHARS = 16

@Composable
fun ManualScreen(
    theme: TerminalTheme,
    topic: String?,
    text: String,
    fontSizeSp: Float,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val title = if (topic.isNullOrBlank()) "man" else "man $topic"
    val emptyText = stringResource(R.string.manual_empty)
    val body = remember(text, theme, emptyText) {
        AnsiParser.parse(text.ifBlank { emptyText }, theme, theme.foreground)
    }
    Column(modifier.fillMaxSize().padding(horizontal = 8.dp)) {
        TermTopBar(title, theme, onBack, stringResource(R.string.back))
        SelectionContainer {
            BasicText(
                text = body,
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(8.dp),
                style = TextStyle(
                    color = theme.foreground,
                    fontFamily = TermFont,
                    fontSize = fontSizeSp.sp,
                    lineHeight = (fontSizeSp * 1.3f).sp,
                    // 1.3.0: si una línea no cabe (móvil en vertical), lo que sigue va con sangría
                    // bajo la columna de descripciones (~16 caracteres) en vez de pegado al borde.
                    textIndent = TextIndent(restLine = (fontSizeSp * HANGING_INDENT_CHARS * 0.6f).sp),
                ),
            )
        }
    }
}
