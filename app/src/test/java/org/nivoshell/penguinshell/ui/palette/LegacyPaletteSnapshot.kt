/*
 * Terminal Launcher
 * Copyright (C) 2026 Terminal Launcher contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package org.nivoshell.penguinshell.ui.palette

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.nivoshell.penguinshell.R
import org.nivoshell.penguinshell.ui.components.TermFont
import org.nivoshell.penguinshell.ui.components.TermLabel
import org.nivoshell.penguinshell.ui.theme.TerminalTheme

/**
 * Paleta 1.1.0: panel a pantalla completa con el mismo fondo, texto plano y sin botones.
 * Se abre con una pulsación larga de un dedo en la salida o con `palette`.
 */
@Composable
fun CommandPalette(
    theme: TerminalTheme,
    favorites: List<String>,
    onPick: (PaletteEntry) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    copyLine: String? = null,
    initialQuery: String = "",
    autoFocus: Boolean = true,
) {
    var query by rememberSaveable { mutableStateOf(initialQuery) }
    val all = remember(favorites, copyLine) { PaletteCatalog.entries(favorites, copyLine) }
    val shown = remember(all, query) { PaletteCatalog.filter(all, query) }
    val focus = remember { FocusRequester() }
    val searchLabel = stringResource(R.string.palette_search)
    val backLabel = stringResource(R.string.back)
    if (autoFocus) LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }
    val base = TextStyle(color = theme.foreground, fontFamily = TermFont, fontSize = 16.sp, lineHeight = 22.sp)

    Box(modifier.fillMaxSize().background(theme.background), contentAlignment = Alignment.TopCenter) {
        Column(Modifier.widthIn(max = 640.dp).fillMaxWidth().padding(horizontal = 20.dp)) {
            Row(Modifier.fillMaxWidth().heightIn(min = 48.dp).padding(top = 20.dp, end = 48.dp), verticalAlignment = Alignment.CenterVertically) {
                TermLabel(
                    "←", theme, color = theme.dim, size = 18,
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .semantics { contentDescription = backLabel }
                        .clickable(role = Role.Button) { onBack() }
                        .padding(end = 16.dp, top = 12.dp, bottom = 12.dp),
                )
                BasicTextField(
                    value = query,
                    onValueChange = { query = it },
                    singleLine = true,
                    textStyle = base,
                    cursorBrush = SolidColor(theme.cursor),
                    keyboardOptions = KeyboardOptions(
                        capitalization = KeyboardCapitalization.None,
                        autoCorrectEnabled = false,
                        imeAction = ImeAction.Go,
                    ),
                    keyboardActions = KeyboardActions(onGo = { shown.firstOrNull()?.let(onPick) }),
                    decorationBox = { inner ->
                        Box {
                            if (query.isEmpty()) TermLabel(searchLabel, theme, color = theme.dim, size = 16)
                            inner()
                        }
                    },
                    modifier = Modifier
                        .weight(1f)
                        .focusRequester(focus)
                        .semantics { contentDescription = searchLabel },
                )
            }
            Spacer(Modifier.height(12.dp))
            if (shown.isEmpty()) {
                TermLabel(stringResource(R.string.palette_no_match), theme, color = theme.dim, modifier = Modifier.padding(vertical = 16.dp))
            }
            LazyColumn(Modifier.fillMaxWidth()) {
                var lastGroup: String? = null
                shown.forEach { e ->
                    if (e.group != lastGroup) {
                        val g = e.group
                        lastGroup = g
                        item(key = "g_$g") {
                            TermLabel(
                                g, theme, color = theme.dim.copy(alpha = 0.8f), size = 12,
                                modifier = Modifier.padding(top = 18.dp, bottom = 4.dp).semantics { heading() },
                            )
                        }
                    }
                    item(key = e.kind.name + e.command) { PaletteRow(e, theme, onPick) }
                }
            }
        }
    }
}

@Composable
private fun PaletteRow(e: PaletteEntry, theme: TerminalTheme, onPick: (PaletteEntry) -> Unit) {
    val (title, hint) = when (e.kind) {
        PaletteKind.CopyLine -> stringResource(R.string.palette_copy_line) to e.description
        PaletteKind.Favorite -> e.description to e.command
        PaletteKind.UiAction -> e.description to e.command
        PaletteKind.Command -> e.description to e.command
        PaletteKind.CommandWithArgs -> e.description to (e.command + " …")
    }
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .clickable(role = Role.Button) { onPick(e) }
            .padding(vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        TermLabel(title, theme, color = if (e.kind == PaletteKind.CopyLine) theme.prompt else theme.foreground, size = 16, modifier = Modifier.weight(1f), maxLines = 2)
        Spacer(Modifier.height(0.dp))
        TermLabel(hint, theme, color = theme.dim, size = 13, maxLines = 1, modifier = Modifier.widthIn(max = 180.dp).padding(start = 12.dp))
    }
}
