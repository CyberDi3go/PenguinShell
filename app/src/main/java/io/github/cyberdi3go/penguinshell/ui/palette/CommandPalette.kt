/*
 * Terminal Launcher
 * Copyright (C) 2026 Terminal Launcher contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.cyberdi3go.penguinshell.ui.palette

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
import io.github.cyberdi3go.penguinshell.R
import io.github.cyberdi3go.penguinshell.ui.components.TermFont
import io.github.cyberdi3go.penguinshell.ui.components.TermLabel
import io.github.cyberdi3go.penguinshell.ui.theme.TerminalTheme

/** Qué hace una entrada de la paleta al tocarla. */
enum class PaletteKind {
    /** Copia la línea pulsada (siempre la primera si se abrió desde una línea). */
    CopyLine,
    /** Abre una app favorita (`open <fav>`). */
    Favorite,
    /** Acción de la UI: ajustes, buscar en el historial. */
    UiAction,
    /** Orden sin argumentos: se escribe en la línea y se ejecuta con Intro (nunca sola). */
    Command,
    /** Orden que necesita argumentos: se escribe en la línea con un espacio. */
    CommandWithArgs,
}

/** Entrada de la paleta. [command] es la orden equivalente que se enseña a la derecha. */
@Immutable
data class PaletteEntry(
    val command: String,
    val description: String,
    val needsArgs: Boolean = false,
    val kind: PaletteKind = if (needsArgs) PaletteKind.CommandWithArgs else PaletteKind.Command,
    val group: String = "",
)

object PaletteCatalog {
    const val GROUP_LINE = "line"
    const val GROUP_FAV = "favorites"
    const val GROUP_UI = "terminal"
    const val GROUP_CMD = "commands"

    /** Órdenes habituales del motor de LÓGICA. Si cambia alguna, actualizar esta lista. */
    val common: List<PaletteEntry> = listOf(
        PaletteEntry("help", "List commands"),
        PaletteEntry("apps", "Installed apps"),
        PaletteEntry("open", "Open an app", needsArgs = true),
        PaletteEntry("shortcuts", "App shortcuts", needsArgs = true),
        PaletteEntry("hide", "Hide an app (no args: list hidden)", needsArgs = true),
        PaletteEntry("unhide", "Show a hidden app again", needsArgs = true),
        PaletteEntry("fastfetch", "Device info"),
        PaletteEntry("btop", "Modern btop++ monitor"),
        PaletteEntry("htop", "Classic htop monitor"),
        PaletteEntry("cmatrix", "Matrix rain"),
        PaletteEntry("pipes", "Animated pipes (pipes.sh)"),
        PaletteEntry("cbonsai", "Procedural ASCII bonsai"),
        PaletteEntry("tty-clock", "Block digital clock"),
        PaletteEntry("notif", "Notification history"),
        PaletteEntry("battery", "Battery status"),
        PaletteEntry("theme", "Switch theme", needsArgs = true),
        PaletteEntry("set", "View or change a setting", needsArgs = true),
        PaletteEntry("history", "Command history"),
        PaletteEntry("man", "Command manual", needsArgs = true),
        PaletteEntry("clear", "Clear screen"),
        PaletteEntry("notify", "Local notification", needsArgs = true),
        PaletteEntry("qr", "Generate QR from text"),
        PaletteEntry("doctor", "System diagnostics"),
        PaletteEntry("exit", "Exit to another launcher"),
    )

    /** Entradas de la UI (sin orden propia en el motor, salvo `settings`). */
    fun uiEntries(): List<PaletteEntry> = listOf(
        PaletteEntry("settings", "Settings", kind = PaletteKind.UiAction, group = GROUP_UI),
        PaletteEntry("Ctrl+R", "Search history", kind = PaletteKind.UiAction, group = GROUP_UI),
    )

    /**
     * Orden: «Copiar esta línea» (si se abrió desde una línea), favoritos, ajustes y búsqueda,
     * y el resto de órdenes.
     */
    fun entries(favorites: List<String>, copyLine: String? = null): List<PaletteEntry> = buildList {
        if (copyLine != null) add(PaletteEntry("copy", copyLine, kind = PaletteKind.CopyLine, group = GROUP_LINE))
        favorites.distinct().forEach { add(PaletteEntry("open $it", it, kind = PaletteKind.Favorite, group = GROUP_FAV)) }
        addAll(uiEntries())
        common.forEach { add(it.copy(group = GROUP_CMD)) }
    }.distinctBy { it.kind.name + it.command }

    fun filter(all: List<PaletteEntry>, query: String): List<PaletteEntry> {
        val q = query.trim()
        if (q.isEmpty()) return all
        return all.filter { it.kind == PaletteKind.CopyLine || it.command.contains(q, ignoreCase = true) || it.description.contains(q, ignoreCase = true) }
    }
}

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
