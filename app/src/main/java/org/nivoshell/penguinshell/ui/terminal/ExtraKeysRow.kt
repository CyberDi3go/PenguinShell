/*
 * Terminal Launcher
 * Copyright (C) 2026 Terminal Launcher contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package org.nivoshell.penguinshell.ui.terminal

import androidx.compose.animation.togetherWith
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.nivoshell.penguinshell.core.TabRules
import org.nivoshell.penguinshell.ui.LocalAnimationsEnabled
import org.nivoshell.penguinshell.ui.components.TermFont
import org.nivoshell.penguinshell.ui.theme.TerminalTheme

/** teclas de la fila sobre el teclado, en este orden. */
val EXTRA_ROW_KEYS = listOf(
    ExtraKey.ESC, ExtraKey.TAB, ExtraKey.CTRL,
    ExtraKey.LEFT, ExtraKey.UP, ExtraKey.RIGHT, ExtraKey.DOWN,
    ExtraKey.PIPE, ExtraKey.SLASH, ExtraKey.TILDE,
)

/** Nombre para TalkBack de cada tecla (inglés). */
fun extraKeyDescription(key: ExtraKey): String = when (key) {
    ExtraKey.ESC -> "Escape"
    ExtraKey.TAB -> "Tab"
    ExtraKey.CTRL -> "Control"
    ExtraKey.LEFT -> "Flecha izquierda"
    ExtraKey.UP -> "Flecha arriba"
    ExtraKey.RIGHT -> "Flecha derecha"
    ExtraKey.DOWN -> "Flecha abajo"
    ExtraKey.PIPE -> "Pipe"
    ExtraKey.SLASH -> "Slash"
    ExtraKey.TILDE -> "Tilde"
    ExtraKey.DASH -> "Dash"
}

/**
 * controles de pestañas en el extremo derecho de la fila: «+» siempre; «n/N» (toque = siguiente)
 * y «×» (cierra la pestaña extra activa) solo con más de una. Mismo estilo que las teclas.
 */
data class TabBar(
    val index: Int,
    val total: Int,
    val closeArmed: Boolean,
    val onNew: () -> Unit,
    val onNext: () -> Unit,
    val onClose: () -> Unit,
)

internal val ExtraKeysHeight = 40.dp

@Composable
fun ExtraKeysRow(theme: TerminalTheme, ctrlArmed: Boolean, onKey: (ExtraKey) -> Unit, modifier: Modifier = Modifier, tabs: TabBar? = null) {
    // Reservar sitio para CTRL aun con letra grande. Al reducirse el ancho
    // se desplazan las teclas, pero las pestañas siguen en su sitio.
    val minKeyWidth = with(LocalDensity.current) { maxOf(48.dp, 32.sp.toDp()) }
    Row(modifier.fillMaxWidth().height(ExtraKeysHeight), verticalAlignment = Alignment.CenterVertically) {
        BoxWithConstraints(Modifier.weight(1f).fillMaxHeight()) {
            KeysRow(theme, ctrlArmed, onKey, canFit = maxWidth >= minKeyWidth * EXTRA_ROW_KEYS.size, minKeyWidth)
        }
        if (tabs != null) TabControls(theme, tabs)
    }
}

@Composable
private fun TabControls(theme: TerminalTheme, tabs: TabBar) {
    val duration = if (LocalAnimationsEnabled.current) TabRules.ANIM_MS else 0
    val label = TabRules.indicator(tabs.index, tabs.total)
    val showClose = TabRules.showClose(tabs.index, tabs.total)
    val enter = androidx.compose.animation.fadeIn(androidx.compose.animation.core.tween(duration)) +
        androidx.compose.animation.expandHorizontally(androidx.compose.animation.core.tween(duration))
    val exit = androidx.compose.animation.fadeOut(androidx.compose.animation.core.tween(duration)) +
        androidx.compose.animation.shrinkHorizontally(androidx.compose.animation.core.tween(duration))
    Row(Modifier.fillMaxHeight().keyDivider(theme.dim), verticalAlignment = Alignment.CenterVertically) {
        androidx.compose.animation.AnimatedVisibility(visible = label != null, enter = enter, exit = exit) {
            TabKey("Pestaña siguiente, ${label ?: ""}", tabs.onNext) {
                androidx.compose.animation.AnimatedContent(
                    targetState = label ?: "",
                    transitionSpec = {
                        androidx.compose.animation.fadeIn(androidx.compose.animation.core.tween(duration)) togetherWith
                            androidx.compose.animation.fadeOut(androidx.compose.animation.core.tween(duration))
                    },
                    label = "tabIndicator",
                ) { text -> KeyText(theme, text, emphasized = false, size = 11) }
            }
        }
        androidx.compose.animation.AnimatedVisibility(visible = showClose, enter = enter, exit = exit) {
            TabKey(
                if (tabs.closeArmed) "Cerrar pestaña, toca otra vez para confirmar" else "Cerrar pestaña",
                tabs.onClose,
                highlight = theme.error.takeIf { tabs.closeArmed },
            ) {
                KeyText(
                    theme, if (tabs.closeArmed) "×?" else "×",
                    emphasized = tabs.closeArmed, size = 16,
                    color = if (tabs.closeArmed) theme.error else theme.prompt,
                )
            }
        }
        TabKey("Pestaña nueva", tabs.onNew) { KeyText(theme, "+", emphasized = false, size = 16) }
    }
}

private fun Modifier.keyDivider(color: Color) = drawBehind {
    val x = if (layoutDirection == LayoutDirection.Ltr) 0f else size.width
    drawLine(color.copy(alpha = 0.32f), Offset(x, size.height * 0.3f), Offset(x, size.height * 0.7f), 1.dp.toPx())
}

private fun Modifier.terminalKey(highlight: Color?, onClick: () -> Unit): Modifier =
    focusProperties { canFocus = false }
        .pointerHoverIcon(PointerIcon.Hand)
        .drawBehind {
            if (highlight != null) {
                val inset = 4.dp.toPx()
                if (size.minDimension > 2 * inset) {
                    drawRoundRect(
                        color = highlight.copy(alpha = 0.15f),
                        topLeft = Offset(inset, inset),
                        size = Size(size.width - 2 * inset, size.height - 2 * inset),
                        cornerRadius = CornerRadius(6.dp.toPx()),
                    )
                }
            }
        }
        .clickable(role = Role.Button, onClick = onClick)

@Composable
private fun TabKey(
    description: String,
    onClick: () -> Unit,
    highlight: Color? = null,
    content: @Composable () -> Unit,
) {
    Box(
        Modifier.widthIn(min = 40.dp).fillMaxHeight()
            .terminalKey(highlight, onClick)
            .semantics { contentDescription = description },
        contentAlignment = Alignment.Center,
    ) { content() }
}

@Composable
private fun KeyText(
    theme: TerminalTheme,
    text: String,
    emphasized: Boolean,
    size: Int,
    color: Color = theme.prompt,
    underline: Boolean = false,
) {
    BasicText(
        text,
        maxLines = 1,
        softWrap = false,
        style = TextStyle(
            color = color,
            fontFamily = TermFont,
            fontSize = size.sp,
            fontWeight = if (emphasized) FontWeight.Bold else FontWeight.Normal,
            textDecoration = if (underline) TextDecoration.Underline else TextDecoration.None,
        ),
    )
}

@Composable
private fun KeysRow(theme: TerminalTheme, ctrlArmed: Boolean, onKey: (ExtraKey) -> Unit, canFit: Boolean, minKeyWidth: Dp) {
    val scroll = rememberScrollState()
    Row(
        Modifier
            .fillMaxWidth()
            .fillMaxHeight()
            .then(if (canFit) Modifier else Modifier.horizontalScroll(scroll)),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        EXTRA_ROW_KEYS.forEach { key ->
            val armed = key == ExtraKey.CTRL && ctrlArmed
            Box(
                Modifier
                    .then(if (canFit) Modifier.weight(1f) else Modifier)
                    .widthIn(min = minKeyWidth)
                    .fillMaxHeight()
                    .then(if (key == ExtraKey.LEFT || key == ExtraKey.PIPE) Modifier.keyDivider(theme.dim) else Modifier)
                    .terminalKey(theme.prompt.takeIf { armed }) { onKey(key) }
                    .semantics {
                        contentDescription = extraKeyDescription(key)
                        if (key == ExtraKey.CTRL) stateDescription = if (ctrlArmed) "Activado" else "Desactivado"
                    },
                contentAlignment = Alignment.Center,
            ) {
                KeyText(
                    theme, key.label,
                    emphasized = armed,
                    size = if (key.label.length == 1) 16 else 12,
                    underline = armed,
                )
            }
        }
    }
}
