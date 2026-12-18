/*
 * Terminal Launcher
 * Copyright (C) 2026 Terminal Launcher contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.cyberdi3go.penguinshell.ui.terminal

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
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.animation.togetherWith
import io.github.cyberdi3go.penguinshell.ui.components.TermFont
import io.github.cyberdi3go.penguinshell.ui.theme.TerminalTheme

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
    ExtraKey.LEFT -> "Left arrow"
    ExtraKey.UP -> "Up arrow"
    ExtraKey.RIGHT -> "Right arrow"
    ExtraKey.DOWN -> "Down arrow"
    ExtraKey.PIPE -> "Pipe"
    ExtraKey.SLASH -> "Slash"
    ExtraKey.TILDE -> "Tilde"
    ExtraKey.DASH -> "Dash"
}

/**
 * fila de teclas extra minimalista (Esc, Tab, Ctrl, flechas, `|`, `/`, `~`).
 * Texto en el acento del tema y la fuente del terminal, sin cajas ni fondos por tecla.
 * Aspecto fino; zona táctil de al menos 48 dp de ancho y 40 dp de alto.
 * No toma el foco. contentDescription intacto; Ctrl armado se ve subrayado.
 */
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

@Composable
fun ExtraKeysRow(theme: TerminalTheme, ctrlArmed: Boolean, onKey: (ExtraKey) -> Unit, modifier: Modifier = Modifier, tabs: TabBar? = null) {
    val minKeyWidth = 48.dp
    val touchHeight = 40.dp
    Row(modifier.fillMaxWidth().height(touchHeight), verticalAlignment = Alignment.CenterVertically) {
        BoxWithConstraints(Modifier.weight(1f).fillMaxHeight()) {
            KeysRow(theme, ctrlArmed, onKey, canFit = maxWidth >= minKeyWidth * EXTRA_ROW_KEYS.size, minKeyWidth)
        }
        if (tabs != null) TabControls(theme, tabs)
    }
}

@Composable
private fun TabControls(theme: TerminalTheme, tabs: TabBar) {
    val label = io.github.cyberdi3go.penguinshell.core.TabRules.indicator(tabs.index, tabs.total)
    val showClose = io.github.cyberdi3go.penguinshell.core.TabRules.showClose(tabs.index, tabs.total)
    val enter = androidx.compose.animation.fadeIn(androidx.compose.animation.core.tween(io.github.cyberdi3go.penguinshell.core.TabRules.ANIM_MS)) +
        androidx.compose.animation.expandHorizontally(androidx.compose.animation.core.tween(io.github.cyberdi3go.penguinshell.core.TabRules.ANIM_MS))
    val exit = androidx.compose.animation.fadeOut(androidx.compose.animation.core.tween(io.github.cyberdi3go.penguinshell.core.TabRules.ANIM_MS)) +
        androidx.compose.animation.shrinkHorizontally(androidx.compose.animation.core.tween(io.github.cyberdi3go.penguinshell.core.TabRules.ANIM_MS))
    Row(Modifier.fillMaxHeight(), verticalAlignment = Alignment.CenterVertically) {
        androidx.compose.animation.AnimatedVisibility(visible = label != null, enter = enter, exit = exit) {
            TabKey(theme, "Next tab, ${label ?: ""}", tabs.onNext) {
                androidx.compose.animation.AnimatedContent(
                    targetState = label ?: "",
                    transitionSpec = {
                        androidx.compose.animation.fadeIn(androidx.compose.animation.core.tween(io.github.cyberdi3go.penguinshell.core.TabRules.ANIM_MS)) togetherWith
                            androidx.compose.animation.fadeOut(androidx.compose.animation.core.tween(io.github.cyberdi3go.penguinshell.core.TabRules.ANIM_MS))
                    },
                    label = "tabIndicator",
                ) { text -> KeyText(theme, text, emphasized = false, size = 11) }
            }
        }
        androidx.compose.animation.AnimatedVisibility(visible = showClose, enter = enter, exit = exit) {
            TabKey(theme, if (tabs.closeArmed) "Close tab, tap again to confirm" else "Close tab", tabs.onClose) {
                KeyText(theme, if (tabs.closeArmed) "×?" else "×", emphasized = tabs.closeArmed, color = if (tabs.closeArmed) theme.error else theme.prompt)
            }
        }
        TabKey(theme, "New tab", tabs.onNew) { KeyText(theme, "+", emphasized = false) }
    }
}

@Composable
private fun TabKey(theme: TerminalTheme, description: String, onClick: () -> Unit, content: @Composable () -> Unit) {
    Box(
        Modifier.widthIn(min = 40.dp).fillMaxHeight()
            .clickable(role = Role.Button, onClick = onClick)
            .semantics { contentDescription = description },
        contentAlignment = Alignment.Center,
    ) { content() }
}

@Composable
private fun KeyText(theme: TerminalTheme, text: String, emphasized: Boolean, size: Int = 12, color: androidx.compose.ui.graphics.Color = theme.prompt) {
    BasicText(
        text,
        style = TextStyle(
            color = color,
            fontFamily = TermFont,
            fontSize = size.sp,
            fontWeight = if (emphasized) FontWeight.Bold else FontWeight.Normal,
        ),
    )
}

@Composable
private fun KeysRow(theme: TerminalTheme, ctrlArmed: Boolean, onKey: (ExtraKey) -> Unit, canFit: Boolean, minKeyWidth: androidx.compose.ui.unit.Dp) {
    run {
        Row(
            Modifier
                .fillMaxWidth()
                .fillMaxHeight()
                .then(if (canFit) Modifier else Modifier.horizontalScroll(rememberScrollState())),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            EXTRA_ROW_KEYS.forEach { key ->
                val armed = key == ExtraKey.CTRL && ctrlArmed
                Box(
                    Modifier
                        .then(if (canFit) Modifier.weight(1f) else Modifier)
                        .widthIn(min = minKeyWidth)
                        .fillMaxHeight()
                        .clickable(role = Role.Button) { onKey(key) }
                        .semantics {
                            contentDescription = extraKeyDescription(key)
                            if (key == ExtraKey.CTRL) stateDescription = if (ctrlArmed) "On" else "Off"
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    BasicText(
                        key.label,
                        style = TextStyle(
                            color = theme.prompt,
                            fontFamily = TermFont,
                            fontSize = 12.sp,
                            fontWeight = if (armed) FontWeight.Bold else FontWeight.Normal,
                            textDecoration = if (armed) TextDecoration.Underline else TextDecoration.None,
                        ),
                    )
                }
            }
        }
    }
}
