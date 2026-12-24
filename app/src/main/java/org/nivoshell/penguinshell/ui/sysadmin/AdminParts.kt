// SPDX-License-Identifier: GPL-3.0-or-later
package org.nivoshell.penguinshell.ui.sysadmin

import org.nivoshell.penguinshell.ui.settings.pressBounce
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.ColumnScope
import org.nivoshell.penguinshell.ui.components.staysInView
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.nivoshell.penguinshell.ui.components.TermFont
import org.nivoshell.penguinshell.ui.settings.studioFocus
import org.nivoshell.penguinshell.ui.terminal.PrivateIme
import org.nivoshell.penguinshell.ui.theme.TerminalTheme
import org.nivoshell.penguinshell.ui.theme.ThemeContrast

/** Colores del panel sacados del tema activo, para que valga igual en los claros y en los oscuros. */
internal class AdminInk(theme: TerminalTheme, accent: Color) {
    val text = theme.foreground
    val faint = theme.dim
    private val dark = ThemeContrast.luminance(theme.background) < .4
    val card = theme.foreground.copy(alpha = if (dark) .10f else .06f)
    val chosen = theme.foreground.copy(alpha = .16f)
    /** El acento se elige aparte del tema: si no se lee sobre este fondo, se usa el del prompt. */
    val accent = if (ThemeContrast.ratio(accent, theme.background) >= 3) accent else theme.prompt
    val onAccent = if (ThemeContrast.luminance(this.accent) > .35) Color.Black else Color.White
    val good = if (dark) Color(0xff4cd694) else Color(0xff0a7a48)
    val warn = if (dark) Color(0xffe9b44c) else Color(0xff8a5a00)
    val bad = if (dark) Color(0xffff7b72) else Color(0xffb3261e)
}

internal val AdminShape = RoundedCornerShape(20.dp)
private val pill = RoundedCornerShape(24.dp)

@Composable
internal fun Words(
    text: String, color: Color, modifier: Modifier = Modifier, size: Int = 14,
    bold: Boolean = false, mono: Boolean = false, lines: Int = Int.MAX_VALUE,
) = BasicText(
    text, modifier, maxLines = lines, overflow = if (lines == Int.MAX_VALUE) TextOverflow.Clip else TextOverflow.Ellipsis,
    style = TextStyle(
        color = color, fontSize = size.sp, lineHeight = (size * 1.35f).sp,
        fontWeight = if (bold) FontWeight.SemiBold else FontWeight.Normal,
        fontFamily = if (mono) TermFont else null,
    ),
)

@Composable
internal fun Pill(
    text: String, ink: AdminInk, modifier: Modifier = Modifier, filled: Boolean = false,
    chosen: Boolean? = null, color: Color = ink.text, enabled: Boolean = true, onClick: () -> Unit,
) {
    val solid = filled || chosen == true
    Box(
        modifier
            .sizeIn(minWidth = 48.dp, minHeight = 48.dp).padding(vertical = 4.dp).pressBounce(enabled)
            .clip(pill)
            .background(when {
                filled -> ink.accent.copy(alpha = if (enabled) 1f else .4f)
                solid -> ink.chosen
                else -> ink.card
            })
            .studioFocus(pill, if (filled) ink.onAccent else ink.accent)
            .then(if (chosen != null) Modifier.semantics { selected = chosen } else Modifier)
            .clickable(enabled = enabled, role = if (chosen != null) Role.Tab else Role.Button, onClick = onClick)
            .heightIn(min = 40.dp).padding(horizontal = 16.dp),
        contentAlignment = Alignment.Center,
    ) {
        Words(text, if (filled) ink.onAccent else color.copy(alpha = if (enabled) 1f else .45f), bold = solid, lines = 1)
    }
}

@Composable
internal fun Field(
    label: String, value: String, ink: AdminInk, modifier: Modifier = Modifier,
    hint: String = "", type: KeyboardType = KeyboardType.Ascii, last: Boolean = false,
    onDone: () -> Unit = {}, onChange: (String) -> Unit,
) {
    var focused by remember { mutableStateOf(false) }
    Column(modifier.staysInView()) {
        if (label.isNotEmpty()) Words(label, ink.faint, Modifier.padding(start = 4.dp, bottom = 4.dp), size = 13)
        PrivateIme {
            BasicTextField(
                value = value,
                onValueChange = { onChange(it.replace('\n', ' ').take(MAX_FIELD)) },
                modifier = Modifier.fillMaxWidth().onFocusChanged { focused = it.isFocused }
                    .semantics { contentDescription = label.ifEmpty { hint } },
                singleLine = true,
                cursorBrush = SolidColor(ink.accent),
                textStyle = TextStyle(color = ink.text, fontSize = 16.sp, fontFamily = TermFont),
                keyboardOptions = KeyboardOptions(autoCorrectEnabled = false, keyboardType = type,
                    imeAction = if (last) ImeAction.Done else ImeAction.Next),
                keyboardActions = if (last) KeyboardActions(onDone = { onDone() }) else KeyboardActions.Default,
                decorationBox = { input ->
                    Box(
                        Modifier.fillMaxWidth().heightIn(min = 48.dp).clip(AdminShape).background(ink.card)
                            .then(if (focused) Modifier.border(1.5.dp, ink.accent.copy(alpha = .8f), AdminShape) else Modifier)
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        contentAlignment = Alignment.CenterStart,
                    ) {
                        if (value.isEmpty()) Words(hint, ink.faint, size = 15, mono = true, lines = 1)
                        input()
                    }
                },
            )
        }
    }
}

/** Formulario: los campos se desplazan y [foot] (el aviso y «Guardar») queda siempre a la vista, también con el teclado. */
@Composable
internal fun AdminForm(foot: @Composable ColumnScope.() -> Unit, fields: @Composable ColumnScope.() -> Unit) =
    Column(Modifier.fillMaxSize()) {
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(top = 8.dp, bottom = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp), content = fields)
        Column(Modifier.padding(vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(8.dp), content = foot)
    }

private const val MAX_FIELD = 1000
