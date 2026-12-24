/*
 * Terminal Launcher
 * Copyright (C) 2026 Terminal Launcher contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package org.nivoshell.penguinshell.ui.components

import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.nivoshell.penguinshell.R
import androidx.compose.ui.text.font.Font
import org.nivoshell.penguinshell.ui.theme.TerminalTheme

/** JetBrains Mono NL 2.304 (OFL-1.1), solo regular y negrita. Licencia en third_party/jetbrains-mono/. */
val TermFont: FontFamily = FontFamily(
    Font(R.font.jetbrains_mono_regular, FontWeight.Normal),
    Font(R.font.jetbrains_mono_bold, FontWeight.Bold),
)

/** Botón con aspecto de terminal: borde fino, texto monoespaciado, objetivo táctil >= 48dp. */
@Composable
fun TermButton(
    text: String,
    theme: TerminalTheme,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    color: Color = theme.foreground,
    big: Boolean = false,
    contentDescription: String? = null,
) {
    Box(
        modifier = modifier
            .sizeIn(minWidth = 48.dp, minHeight = if (big) 64.dp else 48.dp)
            .border(1.dp, color.copy(alpha = 0.8f), RoundedCornerShape(4.dp))
            .clickable(role = Role.Button, onClick = onClick)
            .then(if (contentDescription != null) Modifier.semantics { this.contentDescription = contentDescription } else Modifier)
            .padding(horizontal = 16.dp, vertical = 10.dp),
        contentAlignment = Alignment.Center,
    ) {
        BasicText(
            text = text,
            style = TextStyle(
                color = color,
                fontFamily = TermFont,
                fontSize = if (big) 18.sp else 15.sp,
                fontWeight = if (big) FontWeight.Bold else FontWeight.Normal,
                textAlign = TextAlign.Center,
            ),
        )
    }
}

@Composable
fun TermLabel(
    text: String,
    theme: TerminalTheme,
    modifier: Modifier = Modifier,
    color: Color = theme.foreground,
    size: Int = 15,
    bold: Boolean = false,
    maxLines: Int = Int.MAX_VALUE,
) {
    BasicText(
        text = text,
        modifier = modifier,
        maxLines = maxLines,
        overflow = if (maxLines == Int.MAX_VALUE) TextOverflow.Clip else TextOverflow.Ellipsis,
        style = TextStyle(
            color = color,
            fontFamily = TermFont,
            fontSize = size.sp,
            fontWeight = if (bold) FontWeight.Bold else FontWeight.Normal,
        ),
    )
}

@Composable
fun TermTopBar(title: String, theme: TerminalTheme, onBack: () -> Unit, backLabel: String) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(end = 48.dp), // la zona invisible de pánico (esquina) no tapa el título
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(48.dp)
                .semantics { contentDescription = backLabel }
                .clickable(role = Role.Button, onClick = onBack),
            contentAlignment = Alignment.Center,
        ) {
            TermLabel("←", theme, color = theme.dim, size = 18)
        }
        Spacer(Modifier.width(8.dp))
        TermLabel(title, theme, color = theme.dim, size = 15, maxLines = 2, modifier = Modifier.weight(1f))
    }
}
