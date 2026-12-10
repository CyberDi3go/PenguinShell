/*
 * Terminal Launcher
 * Copyright (C) 2026 Terminal Launcher contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.cyberdi3go.penguinshell.ui.tabs

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.sp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.isImeVisible
import androidx.compose.ui.graphics.graphicsLayer
import io.github.cyberdi3go.penguinshell.core.TabRules
import io.github.cyberdi3go.penguinshell.ui.components.onCleanTap
import io.github.cyberdi3go.penguinshell.ui.linux.ResizeDebounce
import io.github.cyberdi3go.penguinshell.ui.linux.VtScreen
import io.github.cyberdi3go.penguinshell.ui.theme.TerminalTheme

/**
 * la terminal de una pestaña extra: scrollback (arriba) + rejilla (abajo) en una sola lista que
 * sigue el final mientras no se suba a mirar el historial. Toque limpio = abrir el teclado.
 */
@Composable
fun TabTerminalView(
    tab: TabTerm,
    theme: TerminalTheme,
    style: TextStyle,
    onSize: (cols: Int, rows: Int) -> Unit,
    onTap: () -> Unit,
    modifier: Modifier = Modifier,
 /** pulsación larga sobre una fila = copiarla (null = desactivado con `gesture-hold none`). */
    onCopyRow: ((String) -> Unit)? = null,
) {
    val uriHandler = androidx.compose.ui.platform.LocalUriHandler.current
 // Sin navegador instalado, openUri lanza: se ignora en vez de cerrar la app. Solo http/https (UrlSpans).
    val open = remember(uriHandler) {
        androidx.compose.ui.text.LinkInteractionListener { a ->
            (a as? androidx.compose.ui.text.LinkAnnotation.Url)?.url?.let { u ->
                io.github.cyberdi3go.penguinshell.core.UrlSpans.webUrl(u)?.let { w -> runCatching { uriHandler.openUri(w) } }
            }
        }
    }
    val gridStyle = remember(style) { style.copy(lineHeight = (style.fontSize.value * 1.2f).sp) }
    val measurer = rememberTextMeasurer(cacheSize = 2)
    val cell = remember(gridStyle) { measurer.measure("M", gridStyle).size }
    BoxWithConstraints(
        modifier.fillMaxSize().background(theme.background)
            .semantics { contentDescription = "Debian terminal tab" },
    ) {
        val cols = (constraints.maxWidth / cell.width.coerceAtLeast(1)).coerceAtLeast(VtScreen.MIN)
        val rows = (constraints.maxHeight / cell.height.coerceAtLeast(1)).coerceAtLeast(VtScreen.MIN)
        val sized = remember(tab) { BooleanArray(1) }
        LaunchedEffect(tab, cols, rows) {
            if (sized[0]) kotlinx.coroutines.delay(ResizeDebounce.MS)
            sized[0] = true
            onSize(cols, rows)
        }
        val version = tab.version
        val snap = remember(tab, version, theme) {
            val s = tab.screen
            s.locked {
                val h = historySize()
                Snapshot(
                    historyBase = historyDropped,
                    history = (0 until h).map { i -> historyRow(i)!! },
                    grid = mapRows { r -> gridRow(this, r, theme, open) },
                )
            }
        }
        val list = rememberLazyListState()
        val count = snap.history.size + snap.grid.size
 // Sigue el final salvo que el usuario haya subido a leer el scrollback.
        LaunchedEffect(tab, count, version) {
            val last = list.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: -1
            val atEnd = last < 0 || last >= list.layoutInfo.totalItemsCount - 2 - 1
            if (atEnd && count > 0) list.scrollToItem(count - 1)
        }
        val fb = androidx.compose.ui.platform.LocalHapticFeedback.current
 // Toque limpio = teclado; pulsación larga = copia la fila (los enlaces los atiende el propio texto).
        val gestures = Modifier.pointerInput(tab, snap, onCopyRow != null) {
            detectTapGestures(
                onTap = { onTap() },
                onLongPress = if (onCopyRow == null) null else { pos ->
                    val y = pos.y.toInt()
                    val hit = list.layoutInfo.visibleItemsInfo.firstOrNull { y >= it.offset && y < it.offset + it.size }
                    val text = hit?.let { rowPlain(snap, it.index) }
                    if (!text.isNullOrBlank()) {
                        fb.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.LongPress)
                        onCopyRow(text)
                    }
                },
            )
        }
        LazyColumn(state = list, modifier = Modifier.fillMaxSize().then(gestures)) {
            items(snap.history.size, key = { i -> "h" + (snap.historyBase + i) }) { i ->
                val (c, a) = snap.history[i]
                val text = remember(snap.historyBase + i, theme, open) { annotate(c, a, -1, theme, open) }
                BasicText(text, style = gridStyle, maxLines = 1, softWrap = false)
            }
            items(snap.grid.size, key = { r -> "g$r" }) { r ->
                BasicText(snap.grid[r], style = gridStyle, maxLines = 1, softWrap = false)
            }
        }
    }
}

private class Snapshot(val historyBase: Long, val history: List<Pair<CharArray, IntArray>>, val grid: List<AnnotatedString>)

/** Texto plano (sin espacios finales) de la fila [index] de la lista (scrollback primero, luego la rejilla). */
private fun rowPlain(s: Snapshot, index: Int): String? =
    if (index < s.history.size) String(s.history[index].first).trimEnd()
    else s.grid.getOrNull(index - s.history.size)?.text?.trimEnd()

private fun gridRow(s: VtScreen, r: Int, theme: TerminalTheme, open: androidx.compose.ui.text.LinkInteractionListener?): AnnotatedString {
    val c = CharArray(s.cols) { s.charAt(r, it) }
    val a = IntArray(s.cols) { s.attrAt(r, it) }
    val cursor = if (s.cursorVisible && r == s.cursorRow) s.cursorCol else -1
    return annotate(c, a, cursor, theme, open)
}

private fun color(idx: Int, theme: TerminalTheme, default: Color): Color =
    if (idx == 0) default else theme.palette.getOrNull(idx - 1) ?: default

/** Fila → texto con colores del tema; [cursorCol] ≥ 0 pinta el cursor (inverso, color del cursor del tema). */
internal fun annotate(
    chars: CharArray, attrs: IntArray, cursorCol: Int, theme: TerminalTheme,
    open: androidx.compose.ui.text.LinkInteractionListener? = null,
): AnnotatedString {
    val base = styled(chars, attrs, cursorCol, theme)
 // URLs http(s) tocables como en la pestaña 1 (solo http/https; el resto no se enlaza).
    val urls = io.github.cyberdi3go.penguinshell.core.UrlSpans.find(base.text).filter { io.github.cyberdi3go.penguinshell.core.UrlSpans.webUrl(it.url) != null }
    if (urls.isEmpty()) return base
    return buildAnnotatedString {
        append(base)
        val linkStyle = androidx.compose.ui.text.TextLinkStyles(SpanStyle(textDecoration = androidx.compose.ui.text.style.TextDecoration.Underline))
        for (u in urls) addLink(androidx.compose.ui.text.LinkAnnotation.Url(u.url, linkStyle, open), u.start, u.end)
    }
}

private fun styled(chars: CharArray, attrs: IntArray, cursorCol: Int, theme: TerminalTheme): AnnotatedString = buildAnnotatedString {
    var c = 0
    val n = chars.size
    while (c < n) {
        val a = attrs[c]
        val cursor = c == cursorCol
        var end = c + 1
        if (!cursor) while (end < n && attrs[end] == a && end != cursorCol) end++
        var fg = color(VtScreen.fg(a), theme, theme.foreground)
        var bg = color(VtScreen.bg(a), theme, Color.Unspecified)
        if (VtScreen.inverse(a)) { val o = fg; fg = if (bg == Color.Unspecified) theme.background else bg; bg = o }
        if (cursor) { fg = theme.background; bg = theme.cursor }
        withStyle(SpanStyle(color = fg, background = bg, fontWeight = if (VtScreen.bold(a)) FontWeight.Bold else null)) {
            append(String(chars, c, end - c))
        }
        c = end
    }
}

/**
 * pantalla de una pestaña extra: terminal + entrada cruda (1 dp) + fila de teclas extra (con el
 * teclado abierto). Al entrar, un fundido corto con un leve desplazamiento (sin animar con `set anim off`).
 */
@androidx.compose.foundation.layout.ExperimentalLayoutApi
@Composable
fun TabScreen(
    tab: TabTerm,
    controller: TabsController,
    tabBar: io.github.cyberdi3go.penguinshell.ui.terminal.TabBar,
    theme: TerminalTheme,
    fontSizeSp: Float,
    rawInput: io.github.cyberdi3go.penguinshell.ui.linux.RawInputHandle,
    modifier: Modifier = Modifier,
    onCopyRow: ((String) -> Unit)? = null,
) {
    val style = remember(fontSizeSp, theme) { io.github.cyberdi3go.penguinshell.ui.terminal.terminalTextStyle(theme, fontSizeSp) }
    val density = androidx.compose.ui.platform.LocalDensity.current
    val windowWidthDp = with(density) { androidx.compose.ui.platform.LocalWindowInfo.current.containerSize.width.toDp().value }
    val side = io.github.cyberdi3go.penguinshell.ui.terminal.TerminalLayout.sideMarginDp(windowWidthDp).dp
    val anim = io.github.cyberdi3go.penguinshell.ui.LocalAnimationsEnabled.current
    val enter = remember(tab) { androidx.compose.animation.core.Animatable(if (anim) 0f else 1f) }
    LaunchedEffect(tab) {
        enter.animateTo(1f, androidx.compose.animation.core.tween(TabRules.ANIM_MS, easing = androidx.compose.animation.core.FastOutSlowInEasing))
    }
    LaunchedEffect(tab) { rawInput.show() }
    androidx.compose.foundation.layout.Column(
        modifier.fillMaxSize().background(theme.background).padding(horizontal = side)
            .graphicsLayer {
                val p = enter.value
                alpha = 0.4f + 0.6f * p
                translationX = (1f - p) * 12.dp.toPx()
            },
    ) {
        TabTerminalView(
            tab = tab,
            theme = theme,
            style = style,
            onSize = { c, r -> controller.onSize(tab, c, r) },
            onTap = { controller.retry(tab); rawInput.show() },
            onCopyRow = onCopyRow,
            modifier = Modifier.weight(1f),
        )
        io.github.cyberdi3go.penguinshell.ui.linux.RawTerminalInput(
            handle = rawInput,
            onInput = { controller.rawInput(it) },
            appCursor = { tab.screen.appCursorKeys },
        )
        val imeVisible = androidx.compose.foundation.layout.WindowInsets.isImeVisible
        if (io.github.cyberdi3go.penguinshell.core.BottomInsetPolicy.showExtraKeys(imeVisible)) {
            io.github.cyberdi3go.penguinshell.ui.terminal.ExtraKeysRow(
                theme = theme, ctrlArmed = tab.ctrlArmed, onKey = { controller.extraKey(it) }, tabs = tabBar,
            )
        }
        androidx.compose.foundation.layout.Spacer(Modifier.height(io.github.cyberdi3go.penguinshell.core.BottomInsetPolicy.gapDp().dp))
    }
}
