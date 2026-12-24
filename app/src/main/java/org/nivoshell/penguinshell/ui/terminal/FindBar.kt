// SPDX-License-Identifier: GPL-3.0-or-later
package org.nivoshell.penguinshell.ui.terminal

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isShiftPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.nivoshell.penguinshell.ui.components.TermFont
import org.nivoshell.penguinshell.ui.theme.TerminalTheme

/** Búsqueda en la salida: [hits] son los id de las líneas con coincidencia y [current] la elegida. */
@Immutable
data class FindState(val query: String = "", val hits: List<Long> = emptyList(), val current: Int = -1) {
    val line: Long? get() = hits.getOrNull(current)
}

@Composable
internal fun FindBar(find: FindState, theme: TerminalTheme, onQuery: (String) -> Unit, onStep: (older: Boolean) -> Unit, onClose: () -> Unit, modifier: Modifier = Modifier) {
    val focus = remember { FocusRequester() }
    var text by remember { mutableStateOf(TextFieldValue(find.query, TextRange(find.query.length))) }
    val style = remember(theme) { TextStyle(color = theme.foreground, fontFamily = TermFont, fontSize = 15.sp) }
    val shape = RoundedCornerShape(16.dp)
    val preview = androidx.compose.ui.platform.LocalInspectionMode.current
    LaunchedEffect(Unit) { if (!preview) runCatching { focus.requestFocus() } }
    Row(
        modifier.fillMaxWidth().padding(vertical = 6.dp).clip(shape)
            .background(theme.foreground.copy(alpha = .08f).compositeOver(theme.background))
            .border(1.dp, theme.foreground.copy(alpha = .14f), shape)
            .padding(start = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.weight(1f)) {
            if (text.text.isEmpty()) BasicText("Buscar en la salida", style = style.copy(color = theme.dim))
            BasicTextField(
                value = text,
                onValueChange = { v -> val same = v.text == text.text; text = v; if (!same) onQuery(v.text) },
                singleLine = true,
                textStyle = style,
                cursorBrush = SolidColor(theme.cursor),
                keyboardOptions = KeyboardOptions(autoCorrectEnabled = false, imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = { onStep(true) }),
                modifier = Modifier.fillMaxWidth().focusRequester(focus)
                    .semantics { contentDescription = "Buscar en la salida" }
                    .onPreviewKeyEvent { e ->
                        if (e.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                        when (e.key) {
                            Key.Escape -> { onClose(); true }
                            Key.Enter, Key.NumPadEnter -> { onStep(!e.isShiftPressed); true }
                            Key.DirectionUp -> { onStep(true); true }
                            Key.DirectionDown -> { onStep(false); true }
                            else -> false
                        }
                    },
            )
        }
        val count = when {
            find.query.isEmpty() -> ""
            find.hits.isEmpty() -> "nada"
            else -> "${find.current + 1}/${find.hits.size}"
        }
        BasicText(count, style = style.copy(color = if (count == "nada") theme.error else theme.dim, fontSize = 13.sp), maxLines = 1,
            modifier = Modifier.padding(horizontal = 6.dp))
        FindKey("↑", "Coincidencia anterior", theme, find.hits.isNotEmpty()) { onStep(true) }
        FindKey("↓", "Coincidencia siguiente", theme, find.hits.isNotEmpty()) { onStep(false) }
        FindKey("×", "Cerrar la búsqueda", theme, true, onClose)
    }
}

@Composable
private fun FindKey(sign: String, label: String, theme: TerminalTheme, enabled: Boolean, click: () -> Unit) {
    Box(
        Modifier.size(44.dp).clip(RoundedCornerShape(12.dp)).clickable(enabled = enabled, onClickLabel = label, role = Role.Button, onClick = click)
            .semantics { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) { BasicText(sign, style = TextStyle(color = if (enabled) theme.foreground else theme.dim.copy(alpha = .5f), fontFamily = TermFont, fontSize = 18.sp)) }
}

/** «Hay más abajo»: al leer hacia arriba, cuántas líneas quedan por debajo y un toque para volver. */
@Composable
internal fun BelowPill(below: Int, theme: TerminalTheme, modifier: Modifier = Modifier, click: () -> Unit) {
    val shape = RoundedCornerShape(50)
    Row(
        modifier.clip(shape).background(theme.foreground.copy(alpha = .12f).compositeOver(theme.background))
            .border(1.dp, theme.foreground.copy(alpha = .18f), shape)
            .clickable(onClickLabel = "Ir al final", role = Role.Button, onClick = click)
            .defaultMinSize(minHeight = 40.dp).padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        BasicText(if (below == 1) "↓ 1 línea" else "↓ $below líneas", style = TextStyle(color = theme.foreground, fontFamily = TermFont, fontSize = 13.sp), maxLines = 1)
    }
}
